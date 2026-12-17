package top.niunaijun.blackboxa.view.fake

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import cbfg.rvadapter.RVAdapter
import com.afollestad.materialdialogs.MaterialDialog
import com.ferfalk.simplesearchview.SimpleSearchView
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.entity.location.BLocation
import top.niunaijun.blackbox.fake.frameworks.BLocationManager
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.bean.FakeLocationBean
import top.niunaijun.blackboxa.databinding.ActivityListBinding
import top.niunaijun.blackboxa.util.InjectionUtil
import top.niunaijun.blackboxa.util.inflate
import top.niunaijun.blackboxa.util.toast
import top.niunaijun.blackboxa.view.base.BaseActivity


class FakeManagerActivity : BaseActivity() {
    val TAG: String = "FakeManagerActivity"

    private val viewBinding: ActivityListBinding by inflate()

    
    private lateinit var mAdapter: RVAdapter<FakeLocationBean>

    private lateinit var viewModel: FakeLocationViewModel

    private var appList: List<FakeLocationBean> = ArrayList()


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)

        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.fake_location, true)

        mAdapter = RVAdapter<FakeLocationBean>(this,FakeLocationAdapter()).bind(viewBinding.recyclerView)
            .setItemClickListener { _, data, _ ->

                val intent = Intent(this, FollowMyLocationOverlay::class.java)
                intent.putExtra("location", data.fakeLocation)
                intent.putExtra("pkg", data.packageName)

                locationResult.launch(intent)
            }.setItemLongClickListener { _, item, position ->
                disableFakeLocation(item,position)
            }

        viewBinding.recyclerView.layoutManager = LinearLayoutManager(this)


        initSearchView()
        initViewModel()
    }

    private fun disableFakeLocation(item: FakeLocationBean,position:Int) {
        MaterialDialog(this).show {
            title(R.string.close_fake_location)
            message(text = getString(R.string.close_app_fake_location,item.name))
            negativeButton(R.string.cancel)
            positiveButton(R.string.done){
                BLocationManager.disableFakeLocation(currentUserID(),item.packageName)
                toast(getString(R.string.close_fake_location_success,item.name))
                item.fakeLocationPattern = BLocationManager.CLOSE_MODE
                mAdapter.replaceAt(position,item)
            }
        }
    }

    private fun initSearchView() {
        viewBinding.searchView.setOnQueryTextListener(object :
            SimpleSearchView.OnQueryTextListener {
            override fun onQueryTextChange(newText: String): Boolean {
                filterApp(newText)
                return true
            }

            override fun onQueryTextCleared(): Boolean {
                return true
            }

            override fun onQueryTextSubmit(query: String): Boolean {
                return true
            }

        })
    }

    private fun initViewModel() {
        viewModel = ViewModelProvider(this, InjectionUtil.getFakeLocationFactory()).get(
            FakeLocationViewModel::class.java
        )
        loadAppList()
        viewBinding.toolbarLayout.toolbar.setTitle(R.string.fake_location)

        viewModel.appsLiveData.observe(this) {
            if (it != null) {
                this.appList = it
                viewBinding.searchView.setQuery("", false)
                filterApp("")
                if (it.isNotEmpty()) {
                    viewBinding.stateView.showContent()
                } else {
                    viewBinding.stateView.showEmpty()
                }
            }
        }
    }

    private fun loadAppList() {
        viewBinding.stateView.showLoading()
        viewModel.getInstallAppList(currentUserID())
    }

    private val locationResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == RESULT_OK) {

                it.data?.let { data ->
                    val latitude = data.getDoubleExtra("latitude", 0.0)
                    val longitude = data.getDoubleExtra("longitude", 0.0)
                    val pkg = data.getStringExtra("pkg")

                    if (pkg == ALL_PACKAGES) {
                        askApplyScope(latitude, longitude)
                        return@let
                    }

                    viewModel.setPattern(currentUserID(), pkg.toString(), BLocationManager.OWN_MODE)
                    viewModel.setLocation(currentUserID(), pkg.toString(), BLocation(latitude, longitude))

                    toast(getString(R.string.set_location,latitude.toString(), longitude.toString()))

                    loadAppList()
                }

            }
        }


    /** Pilih lokasi di peta lalu terapkan ke semua aplikasi sekaligus. */
    private fun startApplyAll() {
        val intent = Intent(this, FollowMyLocationOverlay::class.java)
        intent.putExtra("pkg", ALL_PACKAGES)
        locationResult.launch(intent)
    }

    private fun askApplyScope(latitude: Double, longitude: Double) {
        MaterialDialog(this).show {
            title(R.string.fake_apply_all_title)
            message(text = getString(R.string.fake_apply_all_message, latitude.toString(), longitude.toString()))
            positiveButton(R.string.fake_apply_this_space) {
                applyToAll(listOf(currentUserID()), latitude, longitude)
            }
            negativeButton(R.string.fake_apply_all_spaces) {
                val ids = try {
                    BlackBoxCore.get().users.map { it.id }
                } catch (e: Exception) {
                    listOf(currentUserID())
                }
                applyToAll(ids.ifEmpty { listOf(currentUserID()) }, latitude, longitude)
            }
            neutralButton(R.string.cancel)
        }
    }

    private fun applyToAll(userIds: List<Int>, latitude: Double, longitude: Double) {
        Thread {
            var total = 0
            val location = BLocation(latitude, longitude)
            for (userId in userIds) {
                val apps = try {
                    BlackBoxCore.get().getInstalledApplications(0, userId)
                } catch (e: Exception) {
                    emptyList()
                }
                for (app in apps) {
                    try {
                        BLocationManager.get().setPattern(userId, app.packageName, BLocationManager.OWN_MODE)
                        BLocationManager.get().setLocation(userId, app.packageName, location)
                        total++
                    } catch (e: Exception) {
                        android.util.Log.e(TAG, "Gagal atur lokasi ${app.packageName}: ${e.message}")
                    }
                }
            }
            runOnUiThread {
                toast(getString(R.string.fake_apply_all_done, total, userIds.size))
                loadAppList()
            }
        }.start()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.fake_apply_all) {
            startApplyAll()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun filterApp(newText: String) {
        val newList = this.appList.filter {
            it.name.contains(newText, true) or it.packageName.contains(newText, true)
        }
        mAdapter.setItems(newList)
    }

    private fun finishWithResult(source: String) {
        intent.putExtra("source", source)
        setResult(Activity.RESULT_OK, intent)
        val imm: InputMethodManager = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        window.peekDecorView()?.run {
            imm.hideSoftInputFromWindow(windowToken, 0)
        }
        finish()
    }


    override fun onBackPressed() {
        if (viewBinding.searchView.isSearchOpen) {
            viewBinding.searchView.closeSearch()
        } else {
            super.onBackPressed()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_search, menu)
        val item = menu!!.findItem(R.id.list_search)
        viewBinding.searchView.setMenuItem(item)
        return true
    }


    companion object {
        private const val ALL_PACKAGES = "*ALL*"

        fun start(context: Context) {
            val intent = Intent(context, FakeManagerActivity::class.java)
            context.startActivity(intent)
        }
    }
}