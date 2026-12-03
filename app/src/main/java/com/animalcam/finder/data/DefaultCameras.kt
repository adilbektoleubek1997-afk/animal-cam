package com.animalcam.finder.data

/**
 * Стартовый каталог (Астана): открытые трансляции, которые владельцы сами публикуют для всех.
 * Городские камеры полиции и акимата закрыты, поэтому здесь только публичные эфиры.
 * Камеры заданы поисковым запросом по прямым эфирам YouTube («#2» — второй найденный эфир),
 * поэтому каталог переживает смену ссылок. Координаты примерные.
 * Свои камеры добавляются кнопкой «+» или через «Поделиться» из YouTube.
 */
object DefaultCameras {
    private fun astana(@Suppress("UNUSED_PARAMETER") n: Int, query: String, lat: Double, lng: Double, where: String) = Camera(
        name = "Астана: $where", type = SourceType.YOUTUBE_SEARCH, url = query,
        region = "Астана", expected = "улицы города", lat = lat, lng = lng,
    )

    val list = listOf(
        astana(1, "Астана веб камера онлайн", 51.1283, 71.4305, "центр (Байтерек)"),
        astana(2, "Астана веб камера онлайн #2", 51.1324, 71.4036, "левый берег"),
        astana(3, "Астана веб камера онлайн #3", 51.1605, 71.4704, "правый берег"),
        astana(4, "Astana live cam", 51.1694, 71.4491, "город"),
        astana(5, "Astana live cam #2", 51.0909, 71.4187, "юг города"),
        Camera(name = "Алматы: веб-камера города", type = SourceType.YOUTUBE_SEARCH,
            url = "Алматы веб камера онлайн", region = "Алматы", expected = "улицы города",
            lat = 43.2389, lng = 76.8897),
    )
}
