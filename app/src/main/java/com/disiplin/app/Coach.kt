package com.disiplin.app

/** Motivasyon içerikleri ve bildirim metinleri. */
object Coach {
    val MILESTONES = listOf(1, 3, 7, 14, 21, 30, 45, 60, 90, 120, 180, 270, 365)

    val quotes = listOf(
        "Motivasyon gelip geçer; disiplin kalır.",
        "Bugün küçük bir adım at. Yarın o adıma minnettar olursun.",
        "Kendine verdiğin sözü tutmak, özgüvenin en sağlam temelidir.",
        "Mükemmel olmak zorunda değilsin; sadece vazgeçmemelisin.",
        "Düşmek başarısızlık değil; kalkmamak vazgeçiştir.",
        "Her gün, olmak istediğin kişiye oy verdiğin bir seçimdir.",
        "Zor olan başlamaktır. Gerisi alışkanlık.",
        "Dürtü bir dalgadır: yükselir, tepe yapar, geçer. Sen kıyıda kal.",
        "Bugünkü rahatsızlık, yarınki özgürlüğün bedelidir.",
        "Kendine nazik ol ama kendini kandırma.",
        "Küçük zaferler, büyük dönüşümlerin tuğlalarıdır.",
        "İhtiyacın olan şey daha fazla irade değil, daha iyi bir plan.",
        "Bir gün daha. Sadece bugün.",
        "İlerleme sessiz olur ama her gün birikir.",
        "Geçmişin seni tanımlamaz; bugünkü seçimlerin tanımlar.",
        "Yorgunken bile devam eden, canı istediğinde başlayandan öndedir.",
        "Bugün kendine iyi bak: uyu, su iç, hareket et, nefes al.",
        "Vazgeçmek istediğin an, çoğu zaman büyüdüğün andır.",
        "Kontrol, 'hayır' diyebildiğin her anda biraz daha geri gelir.",
        "Kendini yargılama, gözlemle. Sonra bir sonraki adımı seç.",
        "Seri bozulsa da emek silinmez; öğrendiklerin sende kalır.",
        "Hedef büyük olabilir; bugünün görevi küçük.",
        "Kendine duyduğun saygı, tutulan her sözle büyür.",
        "Odağını koruyan, hayatını korur.",
        "Bir saat sonra bu ana bakıp 'iyi ki' diyeceksin.",
        "Yavaş ilerlemek, durmaktan her zaman iyidir.",
        "Rutin sıkıcı değil; özgürlüğün iskeletidir.",
        "Yarın daha güçlü uyanmak için bugün güçlü kal.",
        "Başlamak için hazır hissetmeyi bekleme. Hazırlık, başlayınca gelir.",
        "Sabır, görünmeyen ilerlemeye duyulan güvendir."
    )

    val micro = listOf(
        "10 dakika yürüyüşe çık",
        "Bir bardak su iç ve yatağını topla",
        "5 dakika nefes egzersizi yap",
        "Telefonu bir saatliğine başka odada bırak",
        "Minnettar olduğun 3 şeyi yaz",
        "10 sayfa kitap oku",
        "Birine nazik bir mesaj gönder",
        "10 dakika esneme veya hafif spor yap",
        "Yatmadan 30 dakika önce ekranları kapat",
        "Yarının planını bu akşam yaz",
        "5 dakika sessizce otur, sadece nefesini izle",
        "Çalışma alanını toparla",
        "Sağlıklı bir öğün hazırla",
        "10 dakika gün ışığı al",
        "15 dakika yeni bir şey öğren",
        "Günün en önemli işini ilk iş olarak yap",
        "Bugün kendine bir teşekkür et",
        "Ertelediğin küçük bir işi hemen bitir"
    )

    val grounding = listOf(
        "Etrafında gördüğün 5 şeyi say.",
        "Dokunabildiğin 4 şeyi hisset.",
        "Duyduğun 3 sesi fark et.",
        "Alabildiğin 2 kokuyu bul.",
        "Ağzındaki 1 tadı fark et."
    )

    fun quoteOfDay(day: Long): String = quotes[Math.floorMod(day, quotes.size.toLong()).toInt()]
    fun microOfDay(day: Long): String = micro[Math.floorMod(day, micro.size.toLong()).toInt()]

    fun greeting(hour: Int, name: String): String {
        val g = when (hour) {
            in 5..11 -> "Günaydın"
            in 12..17 -> "İyi günler"
            in 18..22 -> "İyi akşamlar"
            else -> "İyi geceler"
        }
        return if (name.isBlank()) g else "$g, ${name.trim()}"
    }

    fun nextMilestone(days: Int): Int? = MILESTONES.firstOrNull { it > days }
    fun prevMilestone(days: Int): Int = MILESTONES.lastOrNull { it <= days } ?: 0

    fun milestoneName(n: Int): String = when (n) {
        1 -> "İlk gün"
        7 -> "Bir hafta"
        14 -> "İki hafta"
        30 -> "Bir ay"
        60 -> "İki ay"
        90 -> "Üç ay"
        180 -> "Yarım yıl"
        365 -> "Bir yıl"
        else -> "$n gün"
    }

    fun moodReply(score: Int): String = when (score) {
        1 -> "Zor bir gün gibi. Kendine yüklenme; küçük bir görev ve bir bardak su yeter."
        2 -> "Biraz ağır. Kısa bir yürüyüş ya da nefes egzersizi iyi gelebilir."
        3 -> "Dengede bir gün. Sakin ilerlemek de ilerlemektir."
        4 -> "Güzel! Bu enerjiyi bir göreve çevir."
        else -> "Harika! Bu hissi hatırla; zor günlerde sana yol gösterir."
    }

    val triggers = listOf(
        "Stres", "Sıkıntı", "Yalnızlık", "Gece / yatakta", "Telefon / sosyal medya",
        "Yorgunluk", "Kızgınlık", "Alışkanlık", "Diğer"
    )

    val templates = listOf("NoFap" to "🛡️", "Sigara" to "🚭", "Şeker" to "🍬", "Sosyal medya" to "📵", "Özel sayaç" to "⏳")

    fun milestoneNote(n: Int): String = when {
        n >= 365 -> "Bir yıl. Artık bu senin yaşam tarzın."
        n >= 180 -> "Yarım yıl boyunca sözünü tuttun."
        n >= 90 -> "Üç ay: ciddi bir dönüşüm."
        n >= 30 -> "Bir ay boyunca her gün seçim yaptın."
        n >= 14 -> "İki hafta. Alışkanlık gevşemeye başlıyor."
        n >= 7 -> "İlk hafta çoğu kişi için en zorudur. Başardın."
        n >= 3 -> "İlk günlerin en zorudur. Buradasın."
        else -> "İlk adım atıldı."
    }
}
