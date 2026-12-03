package com.animalcam.finder.data

/**
 * Стартовый каталог. Это официальные природные трансляции, которые владельцы сами
 * публикуют для всех (explore.org, Africam, зоопарки и заповедники на YouTube).
 * Чтобы каталог не "протухал", большинство камер заданы поисковым запросом:
 * приложение каждый раз находит актуальную прямую трансляцию.
 * Свои камеры можно добавить кнопкой "+" или через "Поделиться" из YouTube.
 */
object DefaultCameras {
    val list = listOf(
        Camera(name = "Бурые медведи, Аляска", type = SourceType.YOUTUBE_SEARCH,
            url = "explore.org brown bear cam Katmai live", region = "США, Аляска", expected = "медведи, лососи, птицы"),
        Camera(name = "Африканский водопой", type = SourceType.YOUTUBE_SEARCH,
            url = "africam live waterhole safari cam", region = "ЮАР", expected = "слоны, антилопы, жирафы"),
        Camera(name = "Водопой в Намибии", type = SourceType.YOUTUBE_SEARCH,
            url = "Namibia desert waterhole live cam", region = "Намибия", expected = "орикс, зебры, шакалы"),
        Camera(name = "Гнездо белоголового орлана", type = SourceType.YOUTUBE_SEARCH,
            url = "bald eagle nest cam live", region = "США", expected = "орланы"),
        Camera(name = "Птичья кормушка", type = SourceType.YOUTUBE_SEARCH,
            url = "bird feeder cam live explore.org", region = "Северная Америка", expected = "мелкие птицы"),
        Camera(name = "Коралловый риф", type = SourceType.YOUTUBE_SEARCH,
            url = "coral reef underwater live cam", region = "Океан", expected = "рыбы, акулы, черепахи"),
        Camera(name = "Пингвины", type = SourceType.YOUTUBE_SEARCH,
            url = "penguin cam live aquarium", region = "Аквариум", expected = "пингвины"),
        Camera(name = "Большие панды", type = SourceType.YOUTUBE_SEARCH,
            url = "giant panda live cam", region = "Китай", expected = "панды"),
        Camera(name = "Волки", type = SourceType.YOUTUBE_SEARCH,
            url = "wolf live cam", region = "США", expected = "волки"),
        Camera(name = "Белые медведи, Черчилл", type = SourceType.YOUTUBE_SEARCH,
            url = "polar bear cam live Churchill", region = "Канада", expected = "белые медведи"),
    )
}
