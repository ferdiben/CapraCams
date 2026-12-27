package it.capracotta.cams

/** Elenco delle webcam. Per aggiungerne una basta aggiungere una riga. */
object WebcamSources {
    val all = listOf(
        // --- capracotta.com (verificate) ---
        Webcam(
            id = "falconi",
            name = "Piazza Falconi",
            source = "capracotta.com / meteo2.it",
            pageUrl = "https://capracotta.com/capracotta/capracotta-webcam/",
            directImageUrl = "https://www.meteo2.it/custom/webcam/capracotta/webcam.php?0",
            liveStreamUrl = "https://player.meteo2.it/hls-clean/webcam7-clean.m3u8",
            liveStreamReferrer = "https://www.meteo2.it/",
        ),
        // --- turismometeo.it ---
        Webcam(
            id = "prato-gentile",
            name = "Prato Gentile (sci di fondo)",
            source = "turismometeo.it",
            pageUrl = "https://www.turismometeo.it/webcam/capracotta-prato-gentile-is",
            imageSelector = "img[src*=pratogentile]",
            liveStreamUrl = "https://streaming-02.dyndns.org/hls/pratogentile.m3u8",
            liveStreamReferrer = "https://www.turismometeo.it/",
        ),
        // Le seguenti sono da verificare: il selettore generico cerca l'immagine "streaming".
        Webcam(
            id = "prato-gentile-piste",
            name = "Prato Gentile – piste e bosco",
            source = "turismometeo.it",
            pageUrl = "https://www.turismometeo.it/webcam/capracotta-prato-gentile-vista-piste-e-bosco-is",
            imageSelector = "img[src*=streaming]",
        ),
        Webcam(
            id = "montecampo",
            name = "Skyline da Hotel Montecampo",
            source = "turismometeo.it",
            pageUrl = "https://www.turismometeo.it/webcam/capracotta-veduta-skyline-da-hotel-montecampo-is",
            imageSelector = "img[src*=streaming]",
        ),
        Webcam(
            id = "falconi-tm",
            name = "Piazza Falconi / Corso S. Antonio",
            source = "turismometeo.it",
            pageUrl = "https://www.turismometeo.it/webcam/capracotta-piazza-falconi-is",
            imageSelector = "img[src*=streaming]",
        ),
        Webcam(
            id = "conte-max",
            name = "Centro storico da Hotel Conte Max",
            source = "turismometeo.it",
            pageUrl = "https://www.turismometeo.it/webcam/capracotta-veduta-da-hotel-capracotta-conte-max",
            imageSelector = "img[src*=streaming]",
        ),
        Webcam(
            id = "santantonio",
            name = "Sant'Antonio",
            source = "capracotta.com",
            pageUrl = "https://capracotta.com/capracotta/capracotta-webcam/",
            imageSelector = "img[src*=santonio]",
            liveStreamUrl = "https://player.meteo2.it/hls-clean/webcam8-clean.m3u8",
            liveStreamReferrer = "https://www.meteo2.it/",
        ),
        // --- Neve Appennino (stazione meteo pro + 4 webcam) ---
        Webcam(
            id = "neve-sud",
            name = "Vista Sud",
            source = "neveappennino.it",
            pageUrl = "https://neveappennino.it/wds/webcam.php",
            directImageUrl = "https://www.neveappennino.it/wds/webcam2.php",
        ),
        Webcam(
            id = "neve-est",
            name = "Vista Est",
            source = "neveappennino.it",
            pageUrl = "https://www.neveappennino.it/foscam5/FoscamCamera_00626EEC631D/snap/webcam.php",
            directImageUrl = "https://www.neveappennino.it/foscam5/FoscamCamera_00626EEC631D/snap/webcam2.php",
        ),
        Webcam(
            id = "neve-nord",
            name = "Vista Nord",
            source = "neveappennino.it",
            pageUrl = "https://www.neveappennino.it/foscam/FoscamCamera_E8ABFAA5AE95/snap/webcam.php",
            directImageUrl = "https://www.neveappennino.it/foscam/FoscamCamera_E8ABFAA5AE95/snap/webcam2.php",
        ),
        Webcam(
            id = "neve-ovest",
            name = "Vista Ovest",
            source = "neveappennino.it",
            pageUrl = "https://www.neveappennino.it/foscam2/FI9800P_00626E8580B0/snap/webcam.php",
            directImageUrl = "https://www.neveappennino.it/foscam2/FI9800P_00626E8580B0/snap/webcam2.php",
        ),
    )
}
