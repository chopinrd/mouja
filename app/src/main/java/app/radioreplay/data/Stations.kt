package app.radioreplay.data

/** All stations the app offers, in the order shown on the "choose your radio" screen. */
object Stations {
    val all: List<Station> = listOf(Radio2mSource(), Medi1Source(), HitRadioSource())

    fun byId(id: String): Station = all.firstOrNull { it.id == id } ?: all.first()
}
