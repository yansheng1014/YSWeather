package com.ys.weather.model

object CityCatalog {
    val defaultCity = CityLocation(
        id = "hangzhou",
        name = "杭州",
        admin = "浙江",
        latitude = 30.2741,
        longitude = 120.1551
    )

    val presets: List<CityLocation> = listOf(
        CityLocation("beijing", "北京", "北京", 39.9042, 116.4074),
        CityLocation("shanghai", "上海", "上海", 31.2304, 121.4737),
        CityLocation("guangzhou", "广州", "广东", 23.1291, 113.2644),
        CityLocation("shenzhen", "深圳", "广东", 22.5431, 114.0579),
        defaultCity,
        CityLocation("chengdu", "成都", "四川", 30.5728, 104.0668),
        CityLocation("chongqing", "重庆", "重庆", 29.5630, 106.5516),
        CityLocation("nanjing", "南京", "江苏", 32.0603, 118.7969),
        CityLocation("suzhou", "苏州", "江苏", 31.2989, 120.5853),
        CityLocation("wuhan", "武汉", "湖北", 30.5928, 114.3055),
        CityLocation("xian", "西安", "陕西", 34.3416, 108.9398),
        CityLocation("tianjin", "天津", "天津", 39.0842, 117.2009),
        CityLocation("changsha", "长沙", "湖南", 28.2282, 112.9388),
        CityLocation("zhengzhou", "郑州", "河南", 34.7466, 113.6254),
        CityLocation("nanyang", "南阳", "河南", 32.9908, 112.5283),
        CityLocation("nanyang_wolong", "卧龙区", "河南 · 南阳", 32.9899, 112.5348),
        CityLocation("nanyang_wancheng", "宛城区", "河南 · 南阳", 33.0038, 112.5396),
        CityLocation("nanyang_dengzhou", "邓州市", "河南 · 南阳", 32.6859, 112.0879),
        CityLocation("nanyang_nanzhao", "南召县", "河南 · 南阳", 33.4904, 112.4319),
        CityLocation("nanyang_fangcheng", "方城县", "河南 · 南阳", 33.2545, 113.0127),
        CityLocation("nanyang_xixia", "西峡县", "河南 · 南阳", 33.2977, 111.4819),
        CityLocation("nanyang_zhenping", "镇平县", "河南 · 南阳", 33.0363, 112.2327),
        CityLocation("nanyang_neixiang", "内乡县", "河南 · 南阳", 33.0467, 111.8496),
        CityLocation("nanyang_xichuan", "淅川县", "河南 · 南阳", 33.1372, 111.4866),
        CityLocation("nanyang_sheqi", "社旗县", "河南 · 南阳", 33.0550, 112.9465),
        CityLocation("nanyang_tanghe", "唐河县", "河南 · 南阳", 32.6945, 112.8361),
        CityLocation("nanyang_xinye", "新野县", "河南 · 南阳", 32.5170, 112.3615),
        CityLocation("nanyang_tongbai", "桐柏县", "河南 · 南阳", 32.3792, 113.4289),
        CityLocation("luoyang", "洛阳", "河南", 34.6197, 112.4540),
        CityLocation("kaifeng", "开封", "河南", 34.7972, 114.3076),
        CityLocation("xinyang", "信阳", "河南", 32.1470, 114.0913),
        CityLocation("shangqiu", "商丘", "河南", 34.4142, 115.6564),
        CityLocation("xinxiang", "新乡", "河南", 35.3030, 113.9268),
        CityLocation("anyang", "安阳", "河南", 36.0974, 114.3924),
        CityLocation("xuchang", "许昌", "河南", 34.0355, 113.8526),
        CityLocation("zhoukou", "周口", "河南", 33.6259, 114.6969),
        CityLocation("zhumadian", "驻马店", "河南", 32.9801, 114.0223),
        CityLocation("pingdingshan", "平顶山", "河南", 33.7662, 113.1928),
        CityLocation("jiaozuo", "焦作", "河南", 35.2159, 113.2418),
        CityLocation("luohe", "漯河", "河南", 33.5815, 114.0165),
        CityLocation("puyang", "濮阳", "河南", 35.7618, 115.0293),
        CityLocation("sanmenxia", "三门峡", "河南", 34.7724, 111.2003),
        CityLocation("hebi", "鹤壁", "河南", 35.7472, 114.2974),
        CityLocation("qingdao", "青岛", "山东", 36.0671, 120.3826),
        CityLocation("jinan", "济南", "山东", 36.6512, 117.1201),
        CityLocation("xiamen", "厦门", "福建", 24.4798, 118.0894),
        CityLocation("fuzhou", "福州", "福建", 26.0745, 119.2965),
        CityLocation("hefei", "合肥", "安徽", 31.8206, 117.2272),
        CityLocation("dalian", "大连", "辽宁", 38.9140, 121.6147),
        CityLocation("shenyang", "沈阳", "辽宁", 41.8057, 123.4315),
        CityLocation("harbin", "哈尔滨", "黑龙江", 45.8038, 126.5350),
        CityLocation("kunming", "昆明", "云南", 25.0389, 102.7183),
        CityLocation("sanya", "三亚", "海南", 18.2528, 109.5119),
        CityLocation("haikou", "海口", "海南", 20.0440, 110.1999),
        CityLocation("nanchang", "南昌", "江西", 28.6829, 115.8582),
        CityLocation("nanning", "南宁", "广西", 22.8170, 108.3665),
        CityLocation("guiyang", "贵阳", "贵州", 26.6470, 106.6302),
        CityLocation("taiyuan", "太原", "山西", 37.8706, 112.5489),
        CityLocation("shijiazhuang", "石家庄", "河北", 38.0428, 114.5149),
        CityLocation("changchun", "长春", "吉林", 43.8171, 125.3235),
        CityLocation("lanzhou", "兰州", "甘肃", 36.0611, 103.8343),
        CityLocation("urumqi", "乌鲁木齐", "新疆", 43.8256, 87.6168),
        CityLocation("lhasa", "拉萨", "西藏", 29.6525, 91.1721),
        CityLocation("hongkong", "香港", "香港", 22.3193, 114.1694),
        CityLocation("macau", "澳门", "澳门", 22.1987, 113.5439),
        CityLocation("taipei", "台北", "台湾", 25.0330, 121.5654),
        CityLocation("dali", "大理", "云南", 25.6065, 100.2676),
        CityLocation("lijiang", "丽江", "云南", 26.8550, 100.2278),
        CityLocation("guilin", "桂林", "广西", 25.2736, 110.2900)
    )

    fun nearestCity(lat: Double, lon: Double): CityLocation {
        return presets.minByOrNull { city ->
            val dLat = city.latitude - lat
            val dLon = city.longitude - lon
            dLat * dLat + dLon * dLon
        } ?: defaultCity
    }
}
