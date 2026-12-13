package com.gotravel.app.data

object SeedData {

    /** 开放景区数据的写入版本号：数据重新导出后 +1，App 会补灌一次 */
    const val OPEN_DATA_VERSION = 4
    /** 精选地点（含广东 806 条）的写入版本号 */
    private const val BASE_VERSION = 1
    const val KEY_POI_VER = "poi_v"
    private const val KEY_BASE_VER = "base_v"

    private fun asset(name: String) = "file:///android_asset/seed/$name"

    private val covers = mapOf(
        "poi-window-world" to asset("window-night.jpg"),
        "poi-nantou" to asset("nantou.jpg"),
        "poi-sea-world" to asset("seaside-dinner.jpg"),
        "poi-bay-park" to asset("bay-sunset.jpg"),
        "poi-oct-loft" to asset("loft.jpg"),
        "poi-splendid-valley" to asset("coaster.jpg"),
        "poi-talent-park" to asset("skyline.jpg"),
        "poi-dameisha" to asset("beach.jpg"),
        "poi-jiaochang" to asset("beach.jpg"),
        "poi-lianhua" to asset("skyline.jpg")
    )

    private val basePois: List<PoEntity> = listOf(
        PoEntity("poi-science-park", "科技园", "深圳", 22.5406, 113.9427, "sight",
            null, null, null, 90, "免费", "深圳市南山区科技园", listOf("科技", "园区"), null, "seed-v1", true),
        PoEntity("poi-window-world", "世界之窗", "深圳", 22.5348, 113.9738, "sight",
            "09:30", "18:00", null, 180, "220", "深圳市南山区华侨城", listOf("微缩景观", "夜景"), null, "seed-v1", true),
        PoEntity("poi-nantou", "南头古城", "深圳", 22.5325, 113.9120, "sight",
            null, null, null, 120, "免费", "深圳市南山区南头古城", listOf("历史", "街区"), null, "seed-v1", true),
        PoEntity("poi-sea-world", "蛇口海上世界", "深圳", 22.4882, 113.9010, "food",
            null, null, null, 120, "免费", "深圳市南山区蛇口", listOf("商圈", "美食"), null, "seed-v1", true),
        PoEntity("poi-bay-park", "深圳湾公园", "深圳", 22.5055, 113.9455, "park",
            null, null, null, 120, "免费", "深圳市南山区深圳湾", listOf("滨海", "骑行"), null, "seed-v1", true),
        PoEntity("poi-oct-loft", "华侨城创意园", "深圳", 22.5340, 113.9850, "sight",
            null, null, null, 120, "免费", "深圳市南山区锦绣北路段", listOf("艺术", "文艺"), null, "seed-v1", true),
        PoEntity("poi-splendid-valley", "欢乐谷", "深圳", 22.5346, 113.9825, "sight",
            "09:00", "22:00", null, 240, "230", "深圳市南山区华侨城", listOf("乐园", "刺激"), null, "seed-v1", true),
        PoEntity("poi-talent-park", "人才公园", "深圳", 22.5108, 113.9420, "park",
            null, null, null, 90, "免费", "深圳市南山区深圳湾", listOf("夜景", "跑步"), null, "seed-v1", true),
        PoEntity("poi-oct-harbor", "欢乐海岸", "深圳", 22.5160, 113.9560, "food",
            null, null, null, 150, "免费", "深圳市南山区白石路", listOf("水秀", "餐饮"), null, "seed-v1", true),
        PoEntity("poi-sea-arts", "海上世界文化艺术中心", "深圳", 22.4870, 113.9030, "sight",
            null, null, null, 90, "免费", "深圳市南山区蛇口", listOf("展馆", "建筑"), null, "seed-v1", true),
        PoEntity("poi-dongmen", "东门老街", "深圳", 22.5470, 114.1220, "food",
            null, null, null, 180, "免费", "深圳市罗湖区东门", listOf("老字号", "逛街"), null, "seed-v1", true),
        PoEntity("poi-huaqiangbei", "华强北", "深圳", 22.5405, 114.0850, "food",
            null, null, null, 120, "免费", "深圳市福田区华强北", listOf("电子", "美食街"), null, "seed-v1", true),
        PoEntity("poi-lianhua", "莲花山公园", "深圳", 22.5600, 114.0610, "park",
            null, null, null, 120, "免费", "深圳市福田区红荔路", listOf("登山", "风筝"), null, "seed-v1", true),
        PoEntity("poi-museum", "深圳博物馆", "深圳", 22.5445, 114.0595, "sight",
            null, null, "周一", 120, "免费", "深圳市福田区福中路", listOf("展览", "免费"), null, "seed-v1", true),
        PoEntity("poi-dameisha", "大梅沙", "深圳", 22.5945, 114.2970, "park",
            null, null, null, 180, "免费", "深圳市盐田区大梅沙", listOf("海边", "踏浪"), null, "seed-v1", true),
        PoEntity("poi-jiaochang", "较场尾民宿村", "深圳", 22.5178, 114.4808, "hotel",
            null, null, null, 240, "200", "深圳市大鹏新区较场尾", listOf("海边", "民宿"), null, "seed-v1", true),
        PoEntity("poi-xianhu", "仙湖植物园", "深圳", 22.6120, 114.1760, "park",
            null, null, null, 240, "15", "深圳市罗湖区仙湖路", listOf("植物", "禅意"), null, "seed-v1", true)
    )

    val pois: List<PoEntity> = basePois.map { p -> covers[p.id]?.let { p.copy(coverImage = it) } ?: p }

    val cityPois: List<PoEntity> = listOf(
        PoEntity("poi-bj-palace", "故宫", "北京", 39.9163, 116.3972, "sight",
            "08:30", "17:00", "周一", 210, "60", "北京市东城区景山前街4号", listOf("博物馆", "必去"), null, "seed-v1", true),
        PoEntity("poi-bj-temple", "天坛", "北京", 39.8822, 116.4066, "park",
            "06:00", "21:00", null, 120, "15", "北京市东城区天坛路甲1号", listOf("古建", "晨练"), null, "seed-v1", true),
        PoEntity("poi-bj-summer", "颐和园", "北京", 39.9999, 116.2755, "park",
            "06:30", "18:00", null, 180, "30", "北京市海淀区新建宫门路19号", listOf("园林", "昆明湖"), null, "seed-v1", true),
        PoEntity("poi-bj-nanluo", "南锣鼓巷", "北京", 39.9403, 116.4033, "food",
            null, null, null, 120, "免费", "北京市东城区南锣鼓巷", listOf("胡同", "小吃"), null, "seed-v1", true),
        PoEntity("poi-sh-bund", "外滩", "上海", 31.2397, 121.4900, "sight",
            null, null, null, 120, "免费", "上海市黄浦区中山东一路", listOf("夜景", "万国建筑"), null, "seed-v1", true),
        PoEntity("poi-sh-yuyuan", "豫园", "上海", 31.2270, 121.4920, "sight",
            "09:00", "16:30", null, 150, "40", "上海市黄浦区安仁街218号", listOf("园林", "老城厢"), null, "seed-v1", true),
        PoEntity("poi-sh-tianzifang", "田子坊", "上海", 31.2090, 121.4690, "food",
            null, null, null, 90, "免费", "上海市黄浦区泰康路210弄", listOf("弄堂", "小店"), null, "seed-v1", true),
        PoEntity("poi-sh-lujiazui", "陆家嘴", "上海", 31.2397, 121.4998, "sight",
            null, null, null, 120, "免费", "上海市浦东新区陆家嘴", listOf("天际线", "江景"), null, "seed-v1", true),
        PoEntity("poi-gz-tower", "广州塔", "广州", 23.1066, 113.3245, "sight",
            "09:30", "22:30", null, 150, "150", "广州市海珠区阅江西路222号", listOf("地标", "夜景"), null, "seed-v1", true),
        PoEntity("poi-gz-shamian", "沙面", "广州", 23.1070, 113.2390, "sight",
            null, null, null, 120, "免费", "广州市荔湾区沙面", listOf("欧陆建筑", "拍照"), null, "seed-v1", true),
        PoEntity("poi-gz-chenjiaci", "陈家祠", "广州", 23.1290, 113.2440, "sight",
            "08:30", "17:30", null, 90, "10", "广州市荔湾区中山七路恩龙里34号", listOf("岭南建筑", "木雕"), null, "seed-v1", true),
        PoEntity("poi-gz-yongqing", "永庆坊", "广州", 23.1160, 113.2440, "food",
            null, null, null, 120, "免费", "广州市荔湾区恩宁路", listOf("老街", "骑楼"), null, "seed-v1", true),
        PoEntity("poi-hz-westlake", "西湖·断桥", "杭州", 30.2590, 120.1500, "sight",
            null, null, null, 180, "免费", "杭州市西湖区北山街", listOf("湖景", "散步"), null, "seed-v1", true),
        PoEntity("poi-hz-lingyin", "灵隐寺", "杭州", 30.2410, 120.1010, "sight",
            "07:00", "18:00", null, 150, "45", "杭州市西湖区法云弄1号", listOf("古寺", "飞来峰"), null, "seed-v1", true),
        PoEntity("poi-hz-hefang", "河坊街", "杭州", 30.2400, 120.1680, "food",
            null, null, null, 120, "免费", "杭州市上城区河坊街", listOf("小吃", "老字号"), null, "seed-v1", true),
        PoEntity("poi-hz-xixi", "西溪湿地", "杭州", 30.2660, 120.0700, "park",
            "07:30", "17:30", null, 210, "80", "杭州市西湖区天目山路518号", listOf("湿地", "摇橹船"), null, "seed-v1", true),
        PoEntity("poi-cd-kuanzhai", "宽窄巷子", "成都", 30.6690, 104.0570, "sight",
            null, null, null, 120, "免费", "成都市青羊区长顺上街", listOf("老街", "盖碗茶"), null, "seed-v1", true),
        PoEntity("poi-cd-jinli", "锦里", "成都", 30.6450, 104.0430, "food",
            null, null, null, 120, "免费", "成都市武侯区武侯祠大街231号", listOf("小吃", "夜景"), null, "seed-v1", true),
        PoEntity("poi-cd-panda", "大熊猫繁育基地", "成都", 30.7330, 104.1470, "park",
            "07:30", "18:00", null, 180, "55", "成都市成华区熊猫大道1375号", listOf("熊猫", "早上去"), null, "seed-v1", true),
        PoEntity("poi-cd-taikoo", "太古里", "成都", 30.6550, 104.0800, "sight",
            null, null, null, 120, "免费", "成都市锦江区中纱帽街8号", listOf("商圈", "美女"), null, "seed-v1", true),
        PoEntity("poi-xa-warriors", "兵马俑", "西安", 34.3850, 109.2780, "sight",
            "08:30", "18:00", null, 210, "120", "西安市临潼区秦陵北路", listOf("必去", "历史"), null, "seed-v1", true),
        PoEntity("poi-xa-pagoda", "大雁塔", "西安", 34.2190, 108.9640, "sight",
            "08:00", "18:30", null, 120, "50", "西安市雁塔区雁塔路", listOf("古塔", "音乐喷泉"), null, "seed-v1", true),
        PoEntity("poi-xa-muslim", "回民街", "西安", 34.2660, 108.9420, "food",
            null, null, null, 120, "免费", "西安市莲湖区北院门", listOf("小吃", "夜市"), null, "seed-v1", true),
        PoEntity("poi-xa-wall", "永宁门城墙", "西安", 34.2510, 108.9470, "sight",
            "08:00", "22:00", null, 150, "54", "西安市碑林区南大街", listOf("城墙", "骑行"), null, "seed-v1", true),
        PoEntity("poi-xm-gulangyu", "鼓浪屿", "厦门", 24.4470, 118.0670, "sight",
            null, null, null, 240, "35", "厦门市思明区鼓浪屿", listOf("海岛", "老别墅"), null, "seed-v1", true),
        PoEntity("poi-xm-zengcuoan", "曾厝垵", "厦门", 24.4250, 118.1050, "food",
            null, null, null, 120, "免费", "厦门市思明区曾厝垵", listOf("小吃", "海边"), null, "seed-v1", true),
        PoEntity("poi-xm-xmu", "厦门大学", "厦门", 24.4350, 118.0960, "sight",
            "08:00", "17:00", null, 120, "免费", "厦门市思明区思明南路422号", listOf("校园", "需预约"), null, "seed-v1", true),
        PoEntity("poi-xm-ring", "环岛路", "厦门", 24.4300, 118.1200, "park",
            null, null, null, 150, "免费", "厦门市思明区环岛南路", listOf("海岸线", "骑行"), null, "seed-v1", true),
        PoEntity("poi-sy-yalong", "亚龙湾", "三亚", 18.2300, 109.6300, "park",
            null, null, null, 240, "免费", "三亚市吉阳区亚龙湾", listOf("沙滩", "浮潜"), null, "seed-v1", true),
        PoEntity("poi-sy-tianya", "天涯海角", "三亚", 18.3000, 109.3600, "sight",
            "07:30", "18:30", null, 120, "68", "三亚市天涯区", listOf("礁石", "打卡"), null, "seed-v1", true),
        PoEntity("poi-sy-wuzhizhou", "蜈支洲岛", "三亚", 18.3120, 109.7700, "sight",
            "08:00", "17:30", null, 300, "144", "三亚市海棠区", listOf("海岛", "潜水"), null, "seed-v1", true),
        PoEntity("poi-sy-dadonghai", "大东海", "三亚", 18.2200, 109.5100, "park",
            null, null, null, 180, "免费", "三亚市吉阳区大东海", listOf("海滩", "热闹"), null, "seed-v1", true),
        PoEntity("poi-cq-hongya", "洪崖洞", "重庆", 29.5630, 106.5790, "sight",
            null, null, null, 120, "免费", "重庆市渝中区嘉陵江滨江路", listOf("夜景", "吊脚楼"), null, "seed-v1", true),
        PoEntity("poi-cq-ciqikou", "磁器口", "重庆", 29.5800, 106.4500, "food",
            null, null, null, 150, "免费", "重庆市沙坪坝区磁器口", listOf("古镇", "小吃"), null, "seed-v1", true),
        PoEntity("poi-cq-liziba", "李子坝", "重庆", 29.5520, 106.5320, "sight",
            null, null, null, 45, "免费", "重庆市渝中区李子坝", listOf("轻轨穿楼", "打卡"), null, "seed-v1", true),
        PoEntity("poi-qd-badaguan", "八大关", "青岛", 36.0530, 120.3450, "sight",
            null, null, null, 120, "免费", "青岛市市南区八大关", listOf("老建筑", "海边"), null, "seed-v1", true),
        PoEntity("poi-qd-trestle", "栈桥", "青岛", 36.0610, 120.3120, "sight",
            null, null, null, 60, "免费", "青岛市市南区太平路", listOf("海景", "标志"), null, "seed-v1", true),
        PoEntity("poi-qd-beer", "青岛啤酒博物馆", "青岛", 36.0790, 120.3480, "sight",
            "08:30", "17:30", null, 90, "60", "青岛市市北区登州路56号", listOf("博物馆", "原浆"), null, "seed-v1", true),
        PoEntity("poi-tk-sensoji", "浅草寺", "东京", 35.7148, 139.7967, "sight",
            "06:00", "17:00", null, 90, "免费", "东京都台东区浅草2-3-1", listOf("寺庙", "仲见世"), null, "seed-v1", true),
        PoEntity("poi-tk-tower", "东京塔", "东京", 35.6586, 139.7454, "sight",
            "09:00", "22:30", null, 90, "1200", "东京都港区芝公园4-2-8", listOf("地标", "夜景"), null, "seed-v1", true),
        PoEntity("poi-tk-meiji", "明治神宫", "东京", 35.6764, 139.6993, "park",
            "05:00", "18:00", null, 90, "免费", "东京都涩谷区代代木神园町1-1", listOf("森林", "神社"), null, "seed-v1", true),
        PoEntity("poi-tk-shibuya", "涩谷十字路口", "东京", 35.6595, 139.7005, "sight",
            null, null, null, 45, "免费", "东京都涩谷区道玄坂", listOf("人潮", "打卡"), null, "seed-v1", true),
        PoEntity("poi-os-osakajo", "大阪城", "大阪", 34.6873, 135.5262, "sight",
            "09:00", "17:00", null, 120, "600", "大阪市中央区大阪城1-1", listOf("城堡", "公园"), null, "seed-v1", true),
        PoEntity("poi-os-dotonbori", "道顿堀", "大阪", 34.6687, 135.5013, "food",
            null, null, null, 150, "免费", "大阪市中央区道顿堀", listOf("章鱼烧", "夜景"), null, "seed-v1", true),
        PoEntity("poi-os-usj", "环球影城", "大阪", 34.6654, 135.4323, "sight",
            "08:30", "21:00", null, 480, "8000", "大阪市此花区樱岛2-1-33", listOf("乐园", "一整天"), null, "seed-v1", true),
        PoEntity("poi-seo-gyeongbok", "景福宫", "首尔", 37.5796, 126.9770, "sight",
            "09:00", "18:00", "周二", 120, "3000", "首尔市钟路区社稷路161", listOf("宫殿", "韩服"), null, "seed-v1", true),
        PoEntity("poi-seo-myeongdong", "明洞", "首尔", 37.5637, 126.9820, "food",
            null, null, null, 120, "免费", "首尔市中区明洞", listOf("购物", "小吃"), null, "seed-v1", true),
        PoEntity("poi-seo-nseoul", "N首尔塔", "首尔", 37.5512, 126.9882, "sight",
            "10:00", "23:00", null, 120, "16000", "首尔市龙山区南山公园路105", listOf("夜景", "南山"), null, "seed-v1", true),
        PoEntity("poi-bkk-grandpalace", "大皇宫", "曼谷", 13.7500, 100.4913, "sight",
            "08:30", "15:30", null, 150, "500", "曼谷帕那空区", listOf("宫殿", "玉佛寺"), null, "seed-v1", true),
        PoEntity("poi-bkk-khaosan", "考山路", "曼谷", 13.7590, 100.4970, "food",
            null, null, null, 120, "免费", "曼谷帕那空区考山路", listOf("背包客", "夜市"), null, "seed-v1", true),
        PoEntity("poi-bkk-siam", "暹罗商圈", "曼谷", 13.7455, 100.5340, "sight",
            "10:00", "22:00", null, 150, "免费", "曼谷巴吞旺区", listOf("商场", "美食"), null, "seed-v1", true),
        PoEntity("poi-sg-gardens", "滨海湾花园", "新加坡", 1.2816, 103.8636, "park",
            "05:00", "02:00", null, 150, "28", "新加坡滨海湾花园", listOf("超级树", "灯光秀"), null, "seed-v1", true),
        PoEntity("poi-sg-sentosa", "圣淘沙", "新加坡", 1.2494, 103.8303, "sight",
            null, null, null, 300, "免费", "新加坡圣淘沙岛", listOf("海岛", "环球影城"), null, "seed-v1", true),
        PoEntity("poi-sg-chinatown", "牛车水", "新加坡", 1.2838, 103.8441, "food",
            null, null, null, 120, "免费", "新加坡牛车水", listOf("唐人街", "小吃"), null, "seed-v1", true),
        PoEntity("poi-par-eiffel", "埃菲尔铁塔", "巴黎", 48.8584, 2.2945, "sight",
            "09:30", "23:00", null, 120, "26", "巴黎战神广场", listOf("地标", "夜景"), null, "seed-v1", true),
        PoEntity("poi-par-louvre", "卢浮宫", "巴黎", 48.8606, 2.3376, "sight",
            "09:00", "18:00", "周二", 240, "22", "巴黎里沃利街", listOf("博物馆", "三宝"), null, "seed-v1", true),
        PoEntity("poi-par-montmartre", "蒙马特高地", "巴黎", 48.8867, 2.3431, "sight",
            null, null, null, 120, "免费", "巴黎十八区", listOf("圣心堂", "画家"), null, "seed-v1", true),
        PoEntity("poi-lon-bigben", "大本钟", "伦敦", 51.5007, -0.1246, "sight",
            null, null, null, 60, "免费", "伦敦威斯敏斯特", listOf("地标", "泰晤士河"), null, "seed-v1", true),
        PoEntity("poi-lon-towerbridge", "伦敦塔桥", "伦敦", 51.5055, -0.0754, "sight",
            "09:30", "18:00", null, 90, "13", "伦敦塔桥", listOf("桥", "河景"), null, "seed-v1", true),
        PoEntity("poi-lon-britishmuseum", "大英博物馆", "伦敦", 51.5194, -0.1270, "sight",
            "10:00", "17:00", null, 180, "免费", "伦敦大罗素街", listOf("博物馆", "免费"), null, "seed-v1", true),
        PoEntity("poi-ny-liberty", "自由女神像", "纽约", 40.6892, -74.0445, "sight",
            "09:00", "17:00", null, 180, "25", "纽约港自由岛", listOf("地标", "渡轮"), null, "seed-v1", true),
        PoEntity("poi-ny-centralpark", "中央公园", "纽约", 40.7829, -73.9654, "park",
            "06:00", "01:00", null, 150, "免费", "纽约曼哈顿", listOf("公园", "跑步"), null, "seed-v1", true),
        PoEntity("poi-ny-timessquare", "时代广场", "纽约", 40.7580, -73.9855, "sight",
            null, null, null, 60, "免费", "纽约百老汇大道", listOf("霓虹", "夜景"), null, "seed-v1", true)
    )

    private val postImages = mapOf(
        "post-1" to listOf(asset("window-night.jpg"), asset("skyline.jpg")),
        "post-2" to listOf(asset("window-night.jpg")),
        "post-3" to listOf(asset("skyline.jpg")),
        "post-4" to listOf(asset("nantou.jpg")),
        "post-5" to listOf(asset("nantou.jpg")),
        "post-6" to listOf(asset("seaside-dinner.jpg")),
        "post-7" to listOf(asset("seaside-dinner.jpg")),
        "post-8" to listOf(asset("bay-sunset.jpg")),
        "post-9" to listOf(asset("skyline.jpg")),
        "post-10" to listOf(asset("loft.jpg")),
        "post-11" to listOf(asset("coaster.jpg")),
        "post-12" to listOf(asset("skyline.jpg"))
    )

    private val basePosts: List<PostEntity> = listOf(
        PostEntity("post-1", "poi-window-world", "guest-1", "微缩景观一天看遍世界，夜景亮灯后别有味道。", emptyList(), 5, daysAgo(1), 12, PostStatus.PUBLISHED),
        PostEntity("post-2", "poi-window-world", "guest-2", "周末人很多，建议开门就进，雕塑区拍照光线最好。", emptyList(), 4, daysAgo(2), 5, PostStatus.PUBLISHED),
        PostEntity("post-3", "poi-window-world", "guest-3", "门口黄牛票别买，官方公众号买票便宜二十。", emptyList(), 4, daysAgo(5), 21, PostStatus.PUBLISHED),
        PostEntity("post-4", "poi-nantou", "guest-1", "古城改造后商业化不少，但街巷里的糖水铺还是老味道。", emptyList(), 4, daysAgo(1), 8, PostStatus.PUBLISHED),
        PostEntity("post-5", "poi-nantou", "guest-4", "牌坊那片拍照人多，往南走两条巷子人少很多。", emptyList(), 5, daysAgo(3), 3, PostStatus.PUBLISHED),
        PostEntity("post-6", "poi-sea-world", "guest-2", "明华中心楼下的海边市集晚上最热闹，酒吧驻唱不错。", emptyList(), 5, daysAgo(1), 15, PostStatus.PUBLISHED),
        PostEntity("post-7", "poi-sea-world", "guest-5", "周末停车位一位难求，建议地铁海上世界站出。", emptyList(), 3, daysAgo(4), 9, PostStatus.PUBLISHED),
        PostEntity("post-8", "poi-bay-park", "guest-3", "骑行沿海线全程无车，日落时分整片海面都是金色。", emptyList(), 5, daysAgo(2), 18, PostStatus.PUBLISHED),
        PostEntity("post-9", "poi-bay-park", "guest-6", "周末傍晚人挤人，工作日去体验好很多。", emptyList(), 4, daysAgo(6), 6, PostStatus.PUBLISHED),
        PostEntity("post-10", "poi-oct-loft", "guest-4", "旧厂房改造的园区，展览和咖啡店密度很高，适合半日闲逛。", emptyList(), 5, daysAgo(1), 11, PostStatus.PUBLISHED),
        PostEntity("post-11", "poi-splendid-valley", "guest-5", "过山车排队一小时起步，买快速通道票值回票价。", emptyList(), 4, daysAgo(2), 7, PostStatus.PUBLISHED),
        PostEntity("post-12", "poi-talent-park", "guest-6", "晚上灯光秀和春笋大厦同框，出片率极高。", emptyList(), 5, daysAgo(3), 14, PostStatus.PUBLISHED),
        PostEntity("post-13", "poi-sea-world", "guest-7", "（待审核示例）海上世界的露天座位傍晚要抢。", emptyList(), 4, daysAgo(0), 0, PostStatus.PENDING)
    )

    val posts: List<PostEntity> = basePosts.map { p ->
        if (p.images.isNotEmpty()) p else p.copy(images = postImages[p.id].orEmpty())
    }

    val comments: List<CommentEntity> = listOf(
        CommentEntity("cmt-1", "post-1", "guest-7", "夜景亮灯是几点？", daysAgo(1), null),
        CommentEntity("cmt-2", "post-1", "guest-1", "大概七点半，天没全黑的时候最好看。", daysAgo(1), "cmt-1"),
        CommentEntity("cmt-3", "post-1", "guest-8", "谢谢，收藏了。", daysAgo(0), "cmt-2"),
        CommentEntity("cmt-4", "post-6", "guest-1", "市集周末有跳蚤市场吗？", daysAgo(1), null),
        CommentEntity("cmt-5", "post-6", "guest-2", "每月第二个周末有，可以留意公众号。", daysAgo(0), "cmt-4"),
        CommentEntity("cmt-6", "post-8", "guest-9", "共享单车能骑进去吗？", daysAgo(2), null),
        CommentEntity("cmt-7", "post-8", "guest-3", "入园不能骑，出园门口有还车点。", daysAgo(2), "cmt-6")
    )

    private fun daysAgo(d: Long): Long = System.currentTimeMillis() - d * 86_400_000L

    private val demoTripIds = listOf(
        "poi-window-world", "poi-bay-park", "poi-jiaochang", "poi-dameisha", "poi-xianhu"
    )

    suspend fun seedAll(db: GoTravelDatabase, demo: Boolean = false) {
        val ctx = com.gotravel.app.AppContainer.appContext
        val prefs = ctx?.getSharedPreferences("gotravel_seed", android.content.Context.MODE_PRIVATE)

        // 精选地点（约 1200 条）也只在版本变化时写一次，避免每次冷启动重写整张表
        val base = pois + cityPois + CitySpots.pois
        val known = base.map { it.city + "|" + it.name }.toHashSet()
        val extra = GuangdongSpots.pois.filter { known.add(it.city + "|" + it.name) }
        val baseDone = prefs?.getInt(KEY_BASE_VER, 0) ?: 0
        if (baseDone < BASE_VERSION) {
            db.poDao().insertAll(base + extra)
            if (prefs != null) prefs.edit().putInt(KEY_BASE_VER, BASE_VERSION).apply()
        }

        val firstPost = db.postDao().byId(posts.first().id)
        if (firstPost == null || firstPost.images.isEmpty()) {
            posts.forEach { db.postDao().insert(it) }
            comments.forEach { db.commentDao().insert(it) }
        }
        if (demo && db.tripDao().active("guest") == null) {
            db.tripDao().upsert(
                TripEntity(
                    id = "trip-guest", userId = "guest", city = "深圳",
                    startType = StartSource.MANUAL.name, startPoiId = null,
                    startLat = 22.6090, startLng = 114.0290, startName = "深圳北站",
                    poiIds = demoTripIds, updatedAt = System.currentTimeMillis()
                )
            )
        }
    }
}

