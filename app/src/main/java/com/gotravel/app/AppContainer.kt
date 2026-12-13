package com.gotravel.app

import android.content.Context
import com.gotravel.app.core.AmapMatrixProvider
import com.gotravel.app.core.AmapService
import com.gotravel.app.core.DistanceMatrixProvider
import com.gotravel.app.core.LocalPostRepository
import com.gotravel.app.core.PoiRepository
import com.gotravel.app.core.PostRepository
import com.gotravel.app.core.TripRepository
import com.gotravel.app.data.GoTravelDatabase
import com.gotravel.app.data.SeedData
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object AppContainer {

    private var database: GoTravelDatabase? = null
    private var debugBuild = false

    @Volatile
    var appContext: Context? = null
        private set

    fun init(context: Context) {
        if (database == null) {
            appContext = context.applicationContext
            debugBuild = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
            database = GoTravelDatabase.get(context)
            // 先落 Key 再初始化地图，App 内填的 Key 才能生效
            com.gotravel.app.core.AmapKeyStore.apply(context)
            AmapService.init(context)
        }
    }

    val db: GoTravelDatabase get() = database!!

    private val seedMutex = Mutex()
    @Volatile
    private var seeded = false

    suspend fun ensureSeeded() {
        if (seeded) return
        seedMutex.withLock {
            if (seeded) return@withLock
            SeedData.seedAll(db, demo = debugBuild)
            seeded = true
        }
    }

    /** 开放景区数据是 15 万条，放后台灌，界面先用手上的精选地点跑起来 */
    private val bgScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
    )

    @Volatile
    private var importing = false

    /** @param onDone 参数为本次写入条数，0 表示无需导入 */
    fun importOpenSpots(onDone: (Int) -> Unit) {
        if (importing) return
        importing = true
        bgScope.launch {
            val n = runCatching {
                val ctx = appContext ?: return@runCatching 0
                val curated = SeedData.pois + SeedData.cityPois +
                    com.gotravel.app.data.CitySpots.pois + com.gotravel.app.data.GuangdongSpots.pois
                val exist = curated.map { it.city + "|" + it.name }.toHashSet()
                com.gotravel.app.data.OpenSpots.importInto(
                    ctx, db,
                    version = SeedData.OPEN_DATA_VERSION,
                    keyVer = SeedData.KEY_POI_VER,
                    existing = exist
                )
            }.getOrDefault(0)
            importing = false
            withContext(kotlinx.coroutines.Dispatchers.Main) { onDone(n) }
        }
    }

    val poiRepository: PoiRepository by lazy { PoiRepository(db) }
    val postRepository: PostRepository by lazy { LocalPostRepository(db) }
    val tripRepository: TripRepository by lazy { TripRepository(db) }

    val matrixProvider: DistanceMatrixProvider by lazy {
        AmapMatrixProvider(db.legDao(), parallel = 4)
    }
}
