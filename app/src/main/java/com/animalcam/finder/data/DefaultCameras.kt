package com.animalcam.finder.data

/**
 * Стартовый каталог. Это официальные природные трансляции, которые владельцы сами
 * публикуют для всех (explore.org, Africam, зоопарки и заповедники на YouTube).
 * Чтобы каталог не "протухал", большинство камер заданы поисковым запросом:
 * приложение каждый раз находит актуальную прямую трансляцию.
 * Координаты примерные: поиск может найти другую трансляцию того же типа.
 * Свои камеры можно добавить кнопкой "+" или через "Поделиться" из YouTube.
 */
object DefaultCameras {
    val list = listOf(
        Camera(name = "Бурые медведи, Аляска", type = SourceType.YOUTUBE_SEARCH,
            url = "explore.org brown bear cam Katmai live", region = "США, Аляска", expected = "медведи, лососи, птицы",
            lat = 58.5545, lng = -155.7786),
        Camera(name = "Африканский водопой", type = SourceType.YOUTUBE_SEARCH,
            url = "africam live waterhole safari cam", region = "ЮАР", expected = "слоны, антилопы, жирафы",
            lat = -24.99, lng = 31.59),
        Camera(name = "Водопой в Намибии", type = SourceType.YOUTUBE_SEARCH,
            url = "Namibia desert waterhole live cam", region = "Намибия", expected = "орикс, зебры, шакалы",
            lat = -24.86, lng = 15.94),
        Camera(name = "Гнездо белоголового орлана", type = SourceType.YOUTUBE_SEARCH,
            url = "bald eagle nest cam live", region = "США", expected = "орланы",
            lat = 43.3, lng = -91.78),
        Camera(name = "Птичья кормушка", type = SourceType.YOUTUBE_SEARCH,
            url = "bird feeder cam live explore.org", region = "Северная Америка", expected = "мелкие птицы",
            lat = 49.12, lng = -85.83),
        Camera(name = "Коралловый риф", type = SourceType.YOUTUBE_SEARCH,
            url = "coral reef underwater live cam", region = "Океан", expected = "рыбы, акулы, черепахи",
            lat = 19.3, lng = -81.38),
        Camera(name = "Пингвины", type = SourceType.YOUTUBE_SEARCH,
            url = "penguin cam live aquarium", region = "Аквариум", expected = "пингвины",
            lat = 36.618, lng = -121.902),
        Camera(name = "Большие панды", type = SourceType.YOUTUBE_SEARCH,
            url = "giant panda live cam", region = "Китай", expected = "панды",
            lat = 30.733, lng = 104.146),
        Camera(name = "Волки", type = SourceType.YOUTUBE_SEARCH,
            url = "wolf live cam", region = "США", expected = "волки",
            lat = 47.9, lng = -91.85),
        Camera(name = "Белые медведи, Черчилл", type = SourceType.YOUTUBE_SEARCH,
            url = "polar bear cam live Churchill", region = "Канада", expected = "белые медведи",
            lat = 58.77, lng = -94.17),
    )
}
