package com.gozdostum.core.common

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class CampusZone(
    val id: String,
    val nameTr: String,
    val aliases: List<String>,
    val categoryTr: String,
    val tactileNoteTr: String,
    val latitude: Double,
    val longitude: Double
)

data class CampusRoutePlan(
    val origin: CampusZone,
    val destination: CampusZone,
    val estimatedMinutes: Int,
    val distanceMeters: Int,
    val stepsTr: List<String>,
    val expectedObstaclesTr: List<String>
) {
    fun toSpokenSummary(): String = buildString {
        append("${origin.nameTr} konumundan ${destination.nameTr} hedefine rota. ")
        append("Yaklaşık $distanceMeters metre, $estimatedMinutes dakika yürüyüş. ")
        append("Adımlar: ")
        stepsTr.forEachIndexed { idx, step ->
            append("${idx + 1}. $step ")
        }
        append("Dikkat edilecek engeller: ")
        append(expectedObstaclesTr.joinToString(". "))
    }
}

data class LiveCompassGuidance(
    val distanceMeters: Int,
    val clockHour: Int,
    val spokenHintTr: String
)

/**
 * Muş Alparslan Üniversitesi (MAUN) Külliyesi erişilebilirlik odaklı kampüs içi
 * rota planlayıcı, GPS+Pusula saat yönü rehberi ve Türkçe sesli rota eşleştirici.
 */
object MaunCampusNavigator {

    private val trLocale = Locale.forLanguageTag("tr-TR")

    val zones: List<CampusZone> = listOf(
        CampusZone(
            id = "uygulamali_bilimler",
            nameTr = "Uygulamalı Bilimler Fakültesi",
            aliases = listOf("uygulamalı bilimler", "ubf", "uygulamali bilimler"),
            categoryTr = "Fakülte",
            tactileNoteTr = "Ana girişte 4 basamaklı merdiven ve sağ tarafta engelli rampası bulunur.",
            latitude = 38.7719,
            longitude = 41.4242
        ),
        CampusZone(
            id = "kutuphane",
            nameTr = "Merkez Kütüphane",
            aliases = listOf("kütüphane", "kutuphane", "merkez kütüphane"),
            categoryTr = "Akademik Birim",
            tactileNoteTr = "Girişte otomatik cam kapı ve zemin katta hissedilebilir yürüme yüzeyi vardır.",
            latitude = 38.7736,
            longitude = 41.4264
        ),
        CampusZone(
            id = "rektorluk",
            nameTr = "Rektörlük ve Öğrenci İşleri",
            aliases = listOf("rektörlük", "rektorluk", "öğrenci işleri", "ogrenci isleri", "idari"),
            categoryTr = "İdari Bina",
            tactileNoteTr = "Ana meydan tarafında rampa, döner kapı yanında normal geçiş kapısı mevcuttur.",
            latitude = 38.7728,
            longitude = 41.4272
        ),
        CampusZone(
            id = "yemekhane",
            nameTr = "Merkezi Yemekhane ve Öğrenci Merkezi",
            aliases = listOf("yemekhane", "öğrenci merkezi", "kantin", "merkezi yemekhane"),
            categoryTr = "Sosyal Alan",
            tactileNoteTr = "Turnike geçişi sağ tarafta geniş engelli kapısından yapılır; öğle saatlerinde yoğunluk olur.",
            latitude = 38.7724,
            longitude = 41.4256
        ),
        CampusZone(
            id = "muhendislik",
            nameTr = "Mühendislik-Mimarlık Fakültesi",
            aliases = listOf("mühendislik", "muhendislik", "mimarlık"),
            categoryTr = "Fakülte",
            tactileNoteTr = "Ana bulvar üzerinde; bina girişinde iki kademeli rampa bulunur.",
            latitude = 38.7742,
            longitude = 41.4251
        ),
        CampusZone(
            id = "fen_edebiyat",
            nameTr = "Fen-Edebiyat Fakültesi",
            aliases = listOf("fen edebiyat", "fen-edebiyat", "edebiyat"),
            categoryTr = "Fakülte",
            tactileNoteTr = "Orta kampüs aksında yer alır, koridorlar geniştir ve asansör mevcuttur.",
            latitude = 38.7731,
            longitude = 41.4245
        ),
        CampusZone(
            id = "egitim",
            nameTr = "Eğitim Fakültesi",
            aliases = listOf("eğitim fakültesi", "egitim", "eğitim"),
            categoryTr = "Fakülte",
            tactileNoteTr = "Giriş önünde servis/ring indirme cebi vardır; araç trafiğine dikkat edilmelidir.",
            latitude = 38.7748,
            longitude = 41.4269
        ),
        CampusZone(
            id = "iibf",
            nameTr = "İktisadi ve İdari Bilimler Fakültesi",
            aliases = listOf("iktisadi", "iibf", "idari bilimler"),
            categoryTr = "Fakülte",
            tactileNoteTr = "Kuzey koridorunda bulunur; giriş kapısı doğuya bakar.",
            latitude = 38.7751,
            longitude = 41.4255
        ),
        CampusZone(
            id = "islami_ilimler",
            nameTr = "İslami İlimler Fakültesi",
            aliases = listOf("islami ilimler", "ilahiyat"),
            categoryTr = "Fakülte",
            tactileNoteTr = "Kampüs camisine yakın konumdadır; bahçe geçişinde taş döşeme vardır.",
            latitude = 38.7715,
            longitude = 41.4278
        ),
        CampusZone(
            id = "saglik_bilimleri",
            nameTr = "Sağlık Bilimleri Fakültesi",
            aliases = listOf("sağlık bilimleri", "saglik", "hemşirelik"),
            categoryTr = "Fakülte",
            tactileNoteTr = "Güney yerleşke hattındadır; giriş rampası sol kanattadır.",
            latitude = 38.7709,
            longitude = 41.4249
        ),
        CampusZone(
            id = "spor_kompleksi",
            nameTr = "Spor Kompleksi ve Kapalı Salon",
            aliases = listOf("spor", "spor salonu", "stadyum", "kompleks"),
            categoryTr = "Sosyal & Spor",
            tactileNoteTr = "Açık otopark kenarından geçilir; park edilmiş araçlara karşı engel radarı açık tutulmalıdır.",
            latitude = 38.7756,
            longitude = 41.4284
        ),
        CampusZone(
            id = "cami",
            nameTr = "Kampüs Camii",
            aliases = listOf("cami", "camii", "mescit"),
            categoryTr = "İbadet",
            tactileNoteTr = "Avlu girişinde basamak ve ayakkabılık alanı bulunur.",
            latitude = 38.7721,
            longitude = 41.4282
        ),
        CampusZone(
            id = "ana_durak",
            nameTr = "Ana Giriş ve Belediye Otobüs / Ring Durağı",
            aliases = listOf("durak", "otobüs durağı", "ana kapı", "ring", "güvenlik"),
            categoryTr = "Ulaşım",
            tactileNoteTr = "Şehir içi otobüsler ve kampüs ringleri burada durur; kaldırım kenarında yaya geçidi vardır.",
            latitude = 38.7704,
            longitude = 41.4268
        ),
        CampusZone(
            id = "kyk_yurt",
            nameTr = "KYK Yurtlar Bölgesi",
            aliases = listOf("yurt", "kyk", "yurtlar"),
            categoryTr = "Barınma",
            tactileNoteTr = "Kampüs ana yolundan yaya kaldırımı ile bağlanır; eğimli yolda kışın kayganlık olabilir.",
            latitude = 38.7765,
            longitude = 41.4235
        )
    )

    private data class EdgeInfo(
        val distanceM: Int,
        val steps: List<String>,
        val obstacles: List<String>
    )

    private val specificRoutes: Map<Pair<String, String>, EdgeInfo> = mapOf(
        ("uygulamali_bilimler" to "kutuphane") to EdgeInfo(
            distanceM = 280,
            steps = listOf(
                "Uygulamalı Bilimler Fakültesi ana kapısından çıkıp sağ taraftaki rampadan ana yaya kaldırımına inin.",
                "Kaldırımı takip ederek yaklaşık 120 metre düz ilerleyin; solunuzda Merkez Meydan açık alanı kalacak.",
                "Yaya geçidi işaretinden karşı kaldırıma geçip 110 metre hafif yokuş yukarı yürüyün.",
                "Sağ kolda hissedilebilir zemin çizgisi Merkez Kütüphane otomatik cam kapısına ulaştırır."
            ),
            obstacles = listOf(
                "Fakülte çıkışında rampa bitiminde bordür yüksekliği farkı",
                "Orta meydan geçişinde kampüs içi araç/servis yolu",
                "Kütüphane önünde bisiklet park demirleri ve oturma bankları"
            )
        ),
        ("uygulamali_bilimler" to "yemekhane") to EdgeInfo(
            distanceM = 220,
            steps = listOf(
                "Uygulamalı Bilimler Fakültesi kapısından çıkıp sola dönün ve bina duvarı hizasından 70 metre yürüyün.",
                "Kavşaktaki kasisli yaya geçidinden karşıya geçin.",
                "130 metre düz ilerlediğinizde Merkezi Yemekhane giriş rampası sağınızda kalacaktır."
            ),
            obstacles = listOf(
                "Öğle arası (11:45–13:30) yoğun öğrenci kalabalığı",
                "Yaya geçidi öncesinde drenaj ızgaraları ve park etmiş araçlar"
            )
        ),
        ("kutuphane" to "ana_durak") to EdgeInfo(
            distanceM = 420,
            steps = listOf(
                "Merkez Kütüphane kapısından çıkıp hafif eğimli ana bulvar kaldırımını takip ederek aşağı doğru 260 metre yürüyün.",
                "Rektörlük meydanı yanındaki yaya geçidinden sağ tarafa geçin.",
                "150 metre ileride güvenlik kulübesi yanındaki Belediye Otobüs ve Ring Durağına ulaşırsınız."
            ),
            obstacles = listOf(
                "Durak çevresinde iniş-biniş yapan otobüsler ve kaldırım direkleri",
                "Meydan kenarında reklam panoları ve elektrik direkleri"
            )
        ),
        ("ana_durak" to "uygulamali_bilimler") to EdgeInfo(
            distanceM = 360,
            steps = listOf(
                "Otobüs durağından indikten sonra kaldırımı takip ederek kampüs içine doğru 180 metre yürüyün.",
                "İlk ana kavşaktan sola dönüp 150 metre ilerleyin.",
                "Sağ kolda Uygulamalı Bilimler Fakültesi rampa ve giriş merdivenleri yer alır."
            ),
            obstacles = listOf(
                "Durak çıkışında yüksek kaldırım taşı",
                "Kavşakta araç dönüş noktası ve aydınlatma direkleri"
            )
        )
    )

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (r * c).roundToInt()
    }

    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg + 360.0) % 360.0).toFloat()
    }

    /**
     * Converts device heading + target bearing into a blind-friendly clock direction (1..12).
     */
    fun computeClockGuidance(
        userLat: Double,
        userLon: Double,
        deviceAzimuthDeg: Float,
        destination: CampusZone
    ): LiveCompassGuidance {
        val dist = distanceMeters(userLat, userLon, destination.latitude, destination.longitude)
        val targetBearing = bearingDegrees(userLat, userLon, destination.latitude, destination.longitude)
        val relative = ((targetBearing - deviceAzimuthDeg) + 360f) % 360f
        val rawClock = ((relative / 30f).roundToInt()) % 12
        val clockHour = if (rawClock == 0) 12 else rawClock
        val hint = when {
            dist <= 25 -> "${destination.nameTr} çok yakında, yaklaşık $dist metre!"
            clockHour == 12 || clockHour == 11 || clockHour == 1 ->
                "Doğru yöndesiniz, ${destination.nameTr} saat $clockHour yönünde, $dist metre."
            else ->
                "${destination.nameTr} saat $clockHour yönünde, $dist metre. Yönünüzü çevirin."
        }
        return LiveCompassGuidance(dist, clockHour, hint)
    }

    fun findZoneByQuery(query: String): CampusZone? {
        val norm = query.trim().lowercase(trLocale)
        if (norm.isBlank()) return null
        return zones.firstOrNull { zone ->
            zone.nameTr.lowercase(trLocale).contains(norm) ||
                zone.aliases.any { norm.contains(it) }
        }
    }

    fun parseSpokenRoute(transcript: String): Pair<CampusZone?, CampusZone?> {
        val lower = transcript.lowercase(trLocale)
        val matched = zones.mapNotNull { zone ->
            val firstIdx = zone.aliases.mapNotNull { alias ->
                val i = lower.indexOf(alias)
                if (i >= 0) i else null
            }.minOrNull()
            if (firstIdx != null) firstIdx to zone else null
        }.sortedBy { it.first }.map { it.second }.distinct()

        return when (matched.size) {
            0 -> null to null
            1 -> null to matched[0]
            else -> matched[0] to matched[1]
        }
    }

    fun buildRoute(originId: String, destinationId: String): CampusRoutePlan {
        val origin = zones.firstOrNull { it.id == originId } ?: zones.first()
        val dest = zones.firstOrNull { it.id == destinationId } ?: zones[1]

        if (origin.id == dest.id) {
            return CampusRoutePlan(
                origin = origin,
                destination = dest,
                estimatedMinutes = 1,
                distanceMeters = 0,
                stepsTr = listOf("Şu anda zaten ${dest.nameTr} bölgesindesiniz. ${dest.tactileNoteTr}"),
                expectedObstaclesTr = listOf("Bina girişindeki basamak veya döner kapıya dikkat edin.")
            )
        }

        val specific = specificRoutes[origin.id to dest.id]
        if (specific != null) {
            return CampusRoutePlan(
                origin = origin,
                destination = dest,
                estimatedMinutes = ((specific.distanceM / 65f) + 1).toInt().coerceAtLeast(2),
                distanceMeters = specific.distanceM,
                stepsTr = specific.steps,
                expectedObstaclesTr = specific.obstacles
            )
        }

        val estDist = distanceMeters(origin.latitude, origin.longitude, dest.latitude, dest.longitude)
            .coerceAtLeast(120)
        val mins = ((estDist / 65f) + 1).toInt().coerceAtLeast(2)
        return CampusRoutePlan(
            origin = origin,
            destination = dest,
            estimatedMinutes = mins,
            distanceMeters = estDist,
            stepsTr = listOf(
                "${origin.nameTr} çıkışından engelli rampasını kullanarak ana yaya kaldırımına çıkın. (${origin.tactileNoteTr})",
                "Ana kampüs bulvarı boyunca kaldırım kenarını referans alarak ilerleyin.",
                "Yaya geçidinden karşıya geçerken sesli ikaz veya engel radarı kamerasını aktif tutun.",
                "${dest.nameTr} yön tabelası ve bina girişine ulaştığınızda: ${dest.tactileNoteTr}"
            ),
            expectedObstaclesTr = listOf(
                "Kampüs içi yaya geçitlerinde servis/ring araçları",
                "Kaldırım üzeri aydınlatma direkleri, çöp kutuları ve banklar",
                "Kış aylarında bina girişlerinde buzlanma veya ıslak zemin",
                "Fakülte önlerindeki basamak ve rampa eğimleri"
            )
        )
    }
}
