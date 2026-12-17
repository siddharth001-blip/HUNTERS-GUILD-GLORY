package com.example.bot

object FreeFireConstants {
    const val HEX_KEY = "2ee44819e9b4598845141067b281621874d0d5d7af9d8f7e00c1e54715b7d1e3"
    const val APP_ID = 100067
    const val RELEASE_VER = "OB55"
    const val DEFAULT_GAME_VERSION = "1.132.21"
    const val DEFAULT_VERSION_CODE = "2019121229"
    const val GA_SV = "1794926872"
    const val UNITY_VERSION = "2018.4.12f1"
    const val DEFAULT_VERCFG_SIGN = "1.7808b26c4b1c200c"
    const val OB55_VERCFG_SIGN_IND = "1.6168622e0868ddbd"
    const val OB55_VERCFG_SIGN_GLOBAL = "1.7808b26c4b1c200c"

    const val URL_VERSION_CHECK = "https://version.ggwhitehawk.com/live/ver.php"
    const val URL_GUEST_REGISTER = "https://100067.connect.garena.com/api/v2/oauth/guest:register"
    const val URL_TOKEN_GRANT_V2 = "https://100067.connect.garena.com/api/v2/oauth/guest/token:grant"
    const val URL_TOKEN_GRANT_FORM = "https://100067.connect.garena.com/oauth/guest/token/grant"
    const val DEFAULT_LOGIN_URL = "https://loginbp.ppmainecoonghj.com"

    val DATADOME_COOKIES = listOf(
        "datadome=y23Z3X17pgkMHEt5zY8dqxC6BIf7WJMgC0RXNbqifHT7t9zajKe_hegFb1Ie9_7JixXpz7FRGVodOn~mWPk_NrqIIhUOXDYqKOahzoRQcyEy77GWEMcdA9_MqPJeM5qv",
        "datadome=nmP601L~4DvFBNemgIhE2d3Y~tR68_GHUaV8WhUdKLhjg74S_YsRWpOCnYL8cNtz58Olr_SEm1GSttQImpJO1j15k2AGGY~bFDp0hfrk6p0Dv_JZSGXJUGhhY_QsQ~5H",
    )

    val AES_KEY: ByteArray = byteArrayOf(
        89, 103, 38, 116, 99, 37, 68, 69,
        117, 104, 54, 37, 90, 99, 94, 56,
    )

    val AES_IV: ByteArray = byteArrayOf(
        54, 111, 121, 90, 68, 114, 50, 50,
        69, 51, 121, 99, 104, 106, 77, 37,
    )

    val KEYSTREAM: ByteArray = byteArrayOf(
        0x30, 0x30, 0x30, 0x32, 0x30, 0x31, 0x37, 0x30,
        0x30, 0x30, 0x30, 0x30, 0x32, 0x30, 0x31, 0x37,
        0x30, 0x30, 0x30, 0x30, 0x30, 0x32, 0x30, 0x31,
        0x37, 0x30, 0x30, 0x30, 0x30, 0x30, 0x32, 0x30,
    )

    val MINI_FIELD_22_BYTES: ByteArray = ProtoAndCrypto.hexToBytes(
        "4747524501010100620200001052aa0d669c6a368f08338060d2ee0690053af84a41edcd3558556ec10f24f4" +
            "6c93ac64ca41a16732c46a2cb071246a79b8929032f9e1b6f4ef331bd53cabf29b09b97349a46e9863c0314e" +
            "1a0d80819fef8aabf03876b3d037db354a7ccb5c1bce96411fb3753f6f50e44c69c4ed617fa30efb8ffc0517" +
            "ff2f636739be1f304d999cfd6fd48bf69454199794c3dc88f55a4bdbd66534d5a061359cdfd1fb680cd37918" +
            "df9fdb3cf7d80067b0a3506c90063cf62b2ccec11e23913a2fd7c4ef091331967bb518a5ad1e551146b90821" +
            "be800883abadde39d6c80a5d798611466c748f075481806c5842ce45e6bd4e3368ec08fe2ec41ceb880cd862" +
            "49eb71693f79f0bccf9e590c3fae12519fe08c7a1905d0927690109e0df28574bb14847225db1a59230e6662" +
            "ed7730e15ff9a6c815cb41b420edeada735a4b03e181037c37c2c850257311df2f07b0a56e759372cbd0268e" +
            "3f13a292ee4373e38ab5096e0342a5e0d7fec6da2bbc265d74baadd2b24ee4f74862f82c21d6694bac53f8ce" +
            "80312a30068a6276a641c19b11d0305c6fe2f531ac7de578b29f543697f5c73663e6f23aa15277b6122dcd4d" +
            "4171e38f9ac0b173f39c58416a16c5c1f4a35acd065ce78f449cf538a249339e763272d458e4ed86c976591a" +
            "9c066b3a37111e44091eb6b5a795249f3e5145db022a6055f2cc675936391312f688f89627845df222a91156" +
            "555225be36f9714a0ba50246d0f003bda3c9c1292ab73b4f79635ddd023218eda93a302d79e023404c143965" +
            "44a930b98ed54771aca7fec10d095587685b473e81a9619764fad9256529dcd6e911f4f4629612287d4ee3ec" +
            "5389f6ec4ec020b0e2aac017232a9197be9e46239ce690fe5d4872b2e98e651510c971667f3aca8b59f3e9d5" +
            "0e43",
    )

    val FIELD_22_BYTES: ByteArray = ProtoAndCrypto.hexToBytes(
        "47475245010101006d020000b260ee08e1f86b4c57f9c70f86bba26ed5d1436bcf52e142db3249d905eded757764991ca31a8373cdd26eab" +
            "91b80f3f1f6f262f4f10b895d7b6937ddba30a27197453890e9da49373f736c679b8254e2f8e1623e91084a5fdd5374fe478ff99e010834553fddeb" +
            "0bec4018d142e49df9bb236675b67e852f92a43586f7a7d4d0d7a197a1d4da32714dab4d069ad53214e2c33b3877420a12459738c4c619cbd815fa8" +
            "78bbd104776bb3e1ac7818d5397b04a666ac57f682763ff2df31bc2f846ddc7904f3dce1bda0c4b01f9698e9166f98c84f92640abe3f6317834a42e" +
            "5c12573b46842c1a6ea8fe6ca9c006dca48a2087e1f983dfb5692771e4a0b15b337ad669b1d08b40862b176bace5331b49a767375b1a8469012aa70" +
            "a67b55fe71b72478201d0b3ac7269c064c960361e92ee7ba8a42cc6b582bf9b965fb388fa9172ad44c4b073ac23c02080a6bcd106b691ffdf4c7cf7" +
            "1e42f2063fcf196e9bddc5e85be1fe5048eb1b31b460efbb46d76195eef9904c4cba326f2e17ff51fec17dd965aa06dadd4ab07d6966e4a7c38e8af" +
            "d66dfde56c872bb87516a8f7313c797e4d80e5ad4a5f7afad95c1e0449254adae052e71a3fb98399f93ab30848e0d23252dd45e6fd41bc5fa7303df" +
            "b846a8fd713a0032a0b0ae96dfba1bbe41d20abd8099e2cb7fccc329d25bd153029139ef05d090a5093ea557693c0a8d491395b8a23ca844b3887dd" +
            "5dfc29ac06f4b9be87883a793211b973465e2644c4f5de02b8ab01571401203fc2740423826858cc6da0194c195d27aac4ec4b9d23d506c1501d064" +
            "40aca3fc180926d75d4a004d3dff21eb4ea1e8c86e6c9627248eff953e1d192d5c8efc006a7e512388ef2ebdb72ee3ad42d719f28e8f994e12ebf4c" +
            "79f2ffe3abd7408ccd2236a7b89b2606247a732c10c4",
    )

    val CRC7_TABLE: IntArray = intArrayOf(
        0, 9, 18, 27, 36, 45, 54, 63, 72, 65, 90, 83, 108, 101, 126, 119, 25, 16, 11, 2, 61, 52, 47, 38,
        81, 88, 67, 74, 117, 124, 103, 110, 50, 59, 32, 41, 22, 31, 4, 13, 122, 115, 104, 97, 94, 87, 76, 69,
        43, 34, 57, 48, 15, 6, 29, 20, 99, 106, 113, 120, 71, 78, 85, 92, 100, 109, 118, 127, 64, 73, 82, 91,
        44, 37, 62, 55, 8, 1, 26, 19, 125, 116, 111, 102, 89, 80, 75, 66, 53, 60, 39, 46, 17, 24, 3, 10,
        86, 95, 68, 77, 114, 123, 96, 105, 30, 23, 12, 5, 58, 51, 40, 33, 79, 70, 93, 84, 107, 98, 121, 112,
        7, 14, 21, 28, 35, 42, 49, 56, 65, 72, 83, 90, 101, 108, 119, 126, 9, 0, 27, 18, 45, 36, 63, 54,
        88, 81, 74, 67, 124, 117, 110, 103, 16, 25, 2, 11, 52, 61, 38, 47, 115, 122, 97, 104, 87, 94, 69, 76,
        59, 50, 41, 32, 31, 22, 13, 4, 106, 99, 120, 113, 78, 71, 92, 85, 34, 43, 48, 57, 6, 15, 20, 29,
        37, 44, 55, 62, 1, 8, 19, 26, 109, 100, 127, 118, 73, 64, 91, 82, 60, 53, 46, 39, 24, 17, 10, 3,
        116, 125, 102, 111, 80, 89, 66, 75, 23, 30, 5, 12, 51, 58, 33, 40, 95, 86, 77, 68, 123, 114, 105, 96,
        14, 7, 28, 21, 42, 35, 56, 49, 70, 79, 84, 93, 98, 107, 112, 121,
    )

    val SERVERS = listOf(
        "BD", "IND", "SG", "ID", "PK", "ME", "BR", "TH", "VN", "US", "EU", "NA", "SAC", "CIS", "LK",
    )

    val REGION_LANG = mapOf(
        "BD" to "bn", "IND" to "hi", "PK" to "ur", "SG" to "en", "ID" to "id",
        "ME" to "ar", "CIS" to "ru", "RU" to "ru", "TH" to "th", "EU" to "en",
        "US" to "en", "SAC" to "es", "LK" to "en", "VN" to "vi", "BR" to "pt", "NA" to "en",
    )

    val REGIONAL_IPS = mapOf(
        "BD" to listOf("103.145.210.140", "103.191.178.178", "103.191.179.228", "103.205.180.12", "103.108.144.50"),
        "IND" to listOf("103.212.144.10", "49.36.128.45", "106.51.72.18", "117.211.89.20"),
        "ME" to listOf("178.130.120.15", "82.167.12.33", "212.100.220.14"),
        "SG" to listOf("103.252.112.5", "118.189.15.22", "165.225.112.44"),
        "ID" to listOf("103.10.66.12", "180.252.88.19", "114.124.200.55"),
        "PK" to listOf("110.37.224.15", "182.185.120.25"),
        "BR" to listOf("177.67.80.12", "189.40.200.18"),
        "TH" to listOf("110.164.10.22", "171.96.224.15"),
        "VN" to listOf("113.161.64.18", "14.161.12.40"),
    )

    val REGIONAL_AREAS = mapOf(
        "BD" to listOf("Dhaka" to "A", "Chittagong" to "B", "Rajshahi" to "C", "Khulna" to "D", "Sylhet" to "E"),
        "IND" to listOf("Mumbai" to "A", "Delhi" to "B", "Bangalore" to "C", "Kolkata" to "D", "Coimbatore" to "TN"),
        "ME" to listOf("Riyadh" to "A", "Dubai" to "B", "Jeddah" to "C", "Cairo" to "D"),
        "SG" to listOf("Singapore" to "A"),
        "ID" to listOf("Jakarta" to "A", "Surabaya" to "B", "Bandung" to "C"),
        "PK" to listOf("Karachi" to "A", "Lahore" to "B", "Islamabad" to "C"),
    )

    data class DeviceSpec(
        val brand: String,
        val model: String,
        val gpuRenderer: String,
        val gpuVersion: String,
        val systemSoftware: String,
        val screenW: Int,
        val screenH: Int,
        val dpi: String,
        val memory: Int,
        val processor: String,
    )

    val DEVICES = listOf(
        DeviceSpec(
            "Samsung", "SM-E135F", "Mali-G52",
            "OpenGL ES 3.2 v1.r38p1-01bet0-mbs2v41_0.6d20ec041e51b2f2d25dfc265586ebe8",
            "Android OS 14 / API-34 (UP1A.231005.007)", 1672, 750, "338", 3702,
            "ARMv7 VFPv3 NEON | 2002 | 8",
        ),
        DeviceSpec(
            "Xiaomi", "Redmi Note 12 Pro", "Adreno (TM) 618",
            "OpenGL ES 3.2 V@415.0",
            "Android OS 13 / API-33 (TP1A.220624.014)", 2400, 1080, "400", 5602,
            "ARM64 FP ASIMD AES | 2304 | 8",
        ),
        DeviceSpec(
            "Samsung", "SM-M135F", "Mali-G68",
            "OpenGL ES 3.2 v1.r38p1",
            "Android OS 13 / API-33 (TP1A.220624.014)", 2400, 1080, "400", 5602,
            "ARM64 FP ASIMD AES | 2400 | 8",
        ),
        DeviceSpec(
            "Realme", "RMX3630", "Adreno (TM) 610",
            "OpenGL ES 3.2 V@0615.98",
            "Android OS 12 / API-31 (SP1A.210812.016)", 1610, 720, "272", 4096,
            "ARM64 FP ASIMD AES | 2200 | 8",
        ),
        DeviceSpec(
            "Vivo", "V2149", "Adreno (TM) 642L",
            "OpenGL ES 3.2 V@0530.0",
            "Android OS 13 / API-33 (TP1A.220624.014)", 2400, 1080, "398", 6144,
            "ARM64 FP ASIMD AES | 2800 | 8",
        ),
        DeviceSpec(
            "OnePlus", "CPH2411", "Adreno (TM) 730",
            "OpenGL ES 3.2 V@0615.0",
            "Android OS 13 / API-33 (TP1A.220624.014)", 2412, 1080, "410", 6400,
            "ARM64 FP ASIMD AES | 3000 | 8",
        ),
        DeviceSpec(
            "Poco", "M4 Pro 5G", "Mali-G57 MC2",
            "OpenGL ES 3.2 v1.r38p1",
            "Android OS 12 / API-31 (SP1A.210812.016)", 2400, 1080, "395", 5602,
            "ARM64 FP ASIMD AES | 2400 | 8",
        ),
    )

    val USER_AGENTS = listOf(
        "GarenaMSDK/4.0.44(Redmi Note 12 Pro;Android 13;bn;BD;app 1.132.21 2019121229;)",
        "GarenaMSDK/4.0.44(Samsung SM-M135F;Android 13;bn;BD;app 1.132.21 2019121229;)",
        "GarenaMSDK/4.0.44(Realme RMX3630;Android 12;bn;BD;app 1.132.21 2019121229;)",
        "GarenaMSDK/4.0.44(Vivo V2149;Android 13;en;BD;app 1.132.21 2019121229;)",
        "GarenaMSDK/4.0.44(OnePlus CPH2411;Android 13;en;BD;app 1.132.21 2019121229;)",
    )

    fun regionBaseUrl(region: String): String {
        val r = region.uppercase()
        return when {
            r == "IND" || r == "IN" -> "https://client.ind.freefiremobile.com"
            r in setOf("BR", "US", "NA", "SAC") -> "https://client.us.freefiremobile.com"
            else -> "https://clientbp.ppmainecoonghj.com"
        }
    }

    // Battle Royale constants (BR Ranked Squad)
    const val BRR_14_1 = "088B823F5EADA61E020101000000000000130002001100014F7328B60F0000004676251400000000000000000000000000000000000000ff00000000cacfa16d"
    const val BRR_14_3 =
        "7e585b531407064e5c060f5c545605510454060e0f565a0855000f5700035a530501545107070f061109074b7d5c47424e1e" +
            "061e091f1409034b0651787401576e46627e7d644e407464567f730e770f637c047f7f051506447b5a645670557f4279637f" +
            "76515773704f597657585a5b565764410b115e59594c1e647e1a714642094a606a66470644425348544360134b7f4e400f6f" +
            "7d705d426a1e410e0a150701447c7d404954417d7c43047e42537d64797c07467f780c5c6e0e797e0b140e4a460f66185362" +
            "65196d0f7241625c4453437e5d4e1d7819574e44790c14044b1d704a5c70461740565e78586c404f455a5a03070f634e0640" +
            "517f0a1b084b734f02707b5b4f79080300447a664575624c725b7d5552565b5c02051506004d060f475f4e737f7d5f0c6773" +
            "42414c7066536701705f70615d4c510f1b054b701a0652646507764e1d055e055f600257431957057013771c61070b150644" +
            "504e7f50407c6e770763610345696871036442551d4b4c007f74720b1404064e49710113505e4479517a405363634a434207" +
            "004e78014d5f784f700a15024a59444b5f7f5e5f5c774554435f1362705041547c6641190b6c6c4005"
    const val BRR_14_7 = "1c07444b420505050507161c627f716373697b5f547150535453"
    const val BRR_14_11 =
        "bbSQ68RnTqvPAtV2KyoVlUpGpMXJXdsTiFVIfJ+7BSOgmZQUjUvIfl0abSNF8A1HaobXTtLCKIlke271rUesYIqWs6tBxcqptWSE" +
            "Nyp+OpIiHEebgPPkp8mJfTKx7/xyTOd5+r5nUtDiWOsvk4x70kFRzYYsXslFyxgcs7i+Gd8pistEh4oIKBhK/pqObAPonP2MRfyk" +
            "XVlwr2aqYNWaiKvwg160yg5QMrxBhKPEktDUEREOLOOqTn7BgyPCchOSmO3O8665pTjHzZx4wKV+Hz7KcuPNqZMWBrsFwcw8/eAC" +
            "ZfvSWDZKhXivvchspGQatFjdQV83z+czsP+ALOPx2Rvf1Yw1LAp5PgOw2clCOQ9hOxyyv8mq4RDK1cJDGOT/L8xrv08eZpExjA7g" +
            "5P6uf0B8To3U8sKTKHevbdoRAC/lUfWL9PaS6jLp9cN9VLgpe1/xpLkc8dw9X4PpGswKOeeuR2Vm8oX15lhOWj3oLMfzgXssimHx" +
            "rAQrRG/nHre5Nn4cXhnA/MAG3SrDErspw+lquHeq4ZGjUpxo+fjKk2SymcYgAO2RW0IsyV9b9vJ5j771OZd2PJs05ThGtVgFA/hW" +
            "g/tAmYv5S0y4y52b1AOiaqtkmp6HNjguqYIaE90v5uOmlBOBeMwMD/Lb3mRs9vQRTZNxN3nsQ/2FZwMbt52n3pUNmSvfLyacmJ1n" +
            "Zy2LDTIXAbRXgk561x4="

    const val BR_JOIN_14_1 = "08FBA33B0522052002041B0222220007000C00010004000547E265AE1080779546762514110104076fa2e8770e748c3f6a68ed75000000ff08080500cacfa16d"
}
