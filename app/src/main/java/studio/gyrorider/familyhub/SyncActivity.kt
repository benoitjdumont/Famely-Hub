package studio.gyrorider.familyhub

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

// Sync over the home Wi-Fi, without any server outside the house.
// One device starts "hôte" and shows a 4-digit code. Another device types the host's
// address and the code; both devices then exchange their data and keep the newest change.
// Plain HTTP on the local network, protected only by the code: meant for home use.
class SyncActivity : AppCompatActivity() {
    private val ink: Int get() = FamilyAppearance.palette(this).ink
    private val muted: Int get() = FamilyAppearance.palette(this).muted
    private val blue: Int get() = FamilyAppearance.palette(this).accent
    private val canvas: Int get() = FamilyAppearance.palette(this).canvas
    private val white = 0xFFFFFFFF.toInt()
    private val port = 8765

    private lateinit var database: FamilyDatabase
    private lateinit var codeLabel: TextView
    private lateinit var addressLabel: TextView
    private lateinit var status: TextView
    private var server: ServerSocket? = null
    private var pairingCode = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = FamilyDatabase(this)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContentView(withRail(this, buildScreen(), "settings"))
    }

    override fun onDestroy() {
        stopHost()
        super.onDestroy()
    }

    private fun buildScreen(): View {
        val section = intent.getStringExtra("section") ?: "all"
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f) 12 else 24), dp(20), dp(if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f) 12 else 24), dp(20))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(label("SYNCHRONISATION", 12, blue, true))
        heading.addView(label("Sur le Wi-Fi de la maison", 24, ink, true))
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(pill("Retour", white, ink).apply { setOnClickListener { finish() } })
        root.addView(header)
        root.addView(space(18))

        // Host card.
        val hostCard = card()
        hostCard.addView(label("Cet appareil garde les données", 16, ink, true))
        hostCard.addView(label(
            "Utilise cet appareil comme point de départ. Il affiche un code à 4 chiffres et son adresse ; laisse cet écran ouvert pendant que les autres appareils se synchronisent. Tout reste sur le Wi-Fi de la maison, sans serveur extérieur.",
            13, muted
        ))
        hostCard.addView(space(12))
        hostCard.addView(pill("Démarrer l'hôte", blue, white).apply {
            setOnClickListener { startHost() }
        })
        hostCard.addView(space(10))
        hostCard.addView(pill("Arrêter l'hôte", white, ink).apply {
            setOnClickListener { stopHost(); status.text = "Hôte arrêté." }
        })
        codeLabel = label("", 28, blue, true)
        addressLabel = label("", 14, ink)
        hostCard.addView(space(12))
        hostCard.addView(codeLabel)
        hostCard.addView(addressLabel)
        if (section == "all" || section == "sync") { root.addView(hostCard); root.addView(space(14)) }

        // Client card.
        val clientCard = card()
        clientCard.addView(label("Rejoindre un appareil", 16, ink, true))
        clientCard.addView(label(
            "Sur un autre appareil de la maison : entre l'adresse affichée par l'hôte (par exemple 192.168.1.20) et le code à 4 chiffres. Les deux appareils échangent leurs données ; en cas de conflit, la modification la plus récente gagne.",
            13, muted
        ))
        val address = EditText(this).apply {
            hint = "Adresse de l'hôte"
            setSingleLine(true)
        }
        val code = EditText(this).apply {
            hint = "Code à 4 chiffres"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        clientCard.addView(address)
        clientCard.addView(code)
        clientCard.addView(space(12))
        clientCard.addView(pill("Synchroniser", blue, white).apply {
            setOnClickListener {
                syncWithHost(address.text.toString().trim(), code.text.toString().trim())
            }
        })
        if (section == "all" || section == "sync") { root.addView(clientCard); root.addView(space(14)) }

        // Magic Import: events read from a photo or pasted text, entirely on this phone.
        val magicCard = card()
        magicCard.addView(label("Magic Import", 16, ink, true))
        magicCard.addView(label(
            "Ajoute des événements depuis une photo (circulaire, affiche, liste) ou depuis un texte copié d'un courriel ou d'un PDF. Le téléphone repère les dates et les heures, et tu choisis ce qui s'ajoute. Rien ne quitte l'appareil.",
            13, muted
        ))
        magicCard.addView(space(10))
        magicCard.addView(pill("Ouvrir Magic Import", blue, white).apply {
            setOnClickListener {
                startActivity(android.content.Intent(this@SyncActivity, MagicImportActivity::class.java))
            }
        })
        if (section == "all" || section == "import") { root.addView(magicCard); root.addView(space(14)) }

        // Weather: the city the forecast is for. Kept on this device only.
        val weatherCard = card()
        weatherCard.addView(label("Météo sur le calendrier", 16, ink, true))
        weatherCard.addView(label(
            "Affiche la météo des 7 prochains jours sous chaque jour du calendrier. Entre le nom de ta ville, par exemple Montréal. Les prévisions viennent d'Open-Meteo, sans compte ni clé, et restent sur l'appareil pour s'afficher même sans réseau.",
            13, muted
        ))
        weatherCard.addView(space(10))
        val cityField = EditText(this).apply {
            hint = "Ville"
            setSingleLine(true)
            setText(Weather.city(this@SyncActivity))
        }
        weatherCard.addView(cityField)
        weatherCard.addView(space(10))
        val weatherStatus = label("", 13, muted)
        weatherCard.addView(pill("Enregistrer la ville", blue, white).apply {
            setOnClickListener {
                val name = cityField.text.toString().trim()
                Weather.saveCity(this@SyncActivity, name)
                if (name.isEmpty()) {
                    weatherStatus.text = "Météo retirée du calendrier."
                } else {
                    readWeather(weatherStatus)
                }
            }
        })
        weatherCard.addView(space(8))
        weatherCard.addView(weatherStatus)
        if (section == "all" || section == "calendar") { root.addView(weatherCard); root.addView(space(14)) }

        // Read-only calendars: optional. The family pastes each calendar's iCal link once.
        val calendarCard = card()
        calendarCard.addView(label("Calendriers en lecture seule (facultatif)", 16, ink, true))
        calendarCard.addView(label(
            "Affiche les rendez-vous de Google, Outlook ou iCloud dans le calendrier de la famille. Il suffit de coller le lien iCal de chaque agenda. Les événements ne se modifient pas ici, et le lien donne accès à l'agenda : ne le partage pas.",
            13, muted
        ))
        calendarCard.addView(space(10))
        val calendarStatus = label("", 13, muted)
        val fields = CalendarLinks.sources.map { (key, name) ->
            val help = when (key) {
                "google" -> "Google Agenda : Paramètres de l'agenda, puis « Adresse secrète au format iCal »."
                "outlook" -> "Outlook : Paramètres, Calendriers partagés, « Publier un calendrier », puis copie le lien ICS."
                else -> "iCloud : sur icloud.com, Calendrier, partage l'agenda en public, puis copie le lien."
            }
            calendarCard.addView(label(name, 14, ink, true))
            calendarCard.addView(label(help, 12, muted))
            val field = EditText(this).apply {
                hint = "Lien iCal de $name"
                setSingleLine(true)
                setText(CalendarLinks.link(this@SyncActivity, key))
            }
            calendarCard.addView(field)
            calendarCard.addView(space(8))
            Triple(key, name, field)
        }
        calendarCard.addView(space(4))
        calendarCard.addView(pill("Enregistrer et lire les calendriers", blue, white).apply {
            setOnClickListener {
                fields.forEach { (key, name, field) ->
                    val url = field.text.toString().trim()
                    if (url.isEmpty()) {
                        CalendarLinks.clearLink(this@SyncActivity, key)
                        database.clearExternalEvents(name)
                    } else {
                        CalendarLinks.saveLink(this@SyncActivity, key, url)
                    }
                }
                readCalendars(calendarStatus)
            }
        })
        calendarCard.addView(space(10))
        calendarCard.addView(pill("Actualiser maintenant", white, ink).apply {
            setOnClickListener { readCalendars(calendarStatus) }
        })
        calendarCard.addView(space(10))
        calendarCard.addView(calendarStatus)
        calendarCard.addView(space(6))
        calendarCard.addView(label(
            "Les calendriers se relisent aussi tout seuls environ toutes les 6 heures, à l'ouverture du calendrier. Un lien vide retire cet agenda.",
            12, muted
        ))
        if (section == "all" || section == "calendar") { root.addView(calendarCard); root.addView(space(14)) }

        status = label("", 14, muted)
        root.addView(status)

        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(canvas)
            addView(root)
        }
    }

    // Reads the forecast for the saved city in the background, then reports the result.
    private fun readWeather(weatherStatus: TextView) {
        weatherStatus.text = "Lecture de la météo…"
        Thread {
            val error = Weather.refresh(this@SyncActivity)
            runOnUiThread { weatherStatus.text = error ?: "Météo mise à jour." }
        }.start()
    }

    // Reads every saved calendar link in the background, then reports what was found.
    private fun readCalendars(calendarStatus: TextView) {
        calendarStatus.text = "Lecture des calendriers…"
        Thread {
            val report = CalendarLinks.refreshAll(this@SyncActivity)
            runOnUiThread {
                calendarStatus.text = if (report.isEmpty()) {
                    "Aucun lien enregistré."
                } else {
                    report.joinToString("\n")
                }
            }
        }.start()
    }

    // ---- Host side ----

    private fun startHost() {
        if (server != null) return
        try {
            val socket = ServerSocket(port)
            server = socket
            pairingCode = (1000 + java.util.Random().nextInt(9000)).toString()
            codeLabel.text = "Code : $pairingCode"
            val addresses = localAddresses()
            addressLabel.text = if (addresses.isEmpty()) {
                "Adresse introuvable. Vérifie le Wi-Fi."
            } else {
                "Adresse : ${addresses.joinToString(" ou ")} (port $port)"
            }
            status.text = "Hôte prêt. En attente d'un appareil."
            Thread { serve(socket) }.start()
        } catch (e: Exception) {
            status.text = "Impossible de démarrer l'hôte : ${e.message ?: "erreur"}"
        }
    }

    private fun stopHost() {
        server?.close()
        server = null
    }

    private fun serve(socket: ServerSocket) {
        while (!socket.isClosed) {
            try {
                val client = socket.accept()
                handleClient(client)
            } catch (e: Exception) {
                if (socket.isClosed) break
                runOnUiThread { status.text = "Erreur pendant la synchronisation : ${e.message ?: ""}" }
            }
        }
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 10000
            val input = sock.getInputStream()
            val output = sock.getOutputStream()
            val headers = readHeaders(input)
            val body = String(readBody(input, contentLength(headers)), Charsets.UTF_8)
            val request = JSONObject(body)
            if (request.optString("code") != pairingCode) {
                writeResponse(output, 403, "{\"error\":\"code\"}")
                runOnUiThread { status.text = "Un appareil a essayé avec un mauvais code." }
                return
            }
            database.importAll(request.getJSONObject("data"))
            writeResponse(output, 200, database.exportAll().toString())
            runOnUiThread { status.text = "Synchronisé avec un autre appareil." }
        }
    }

    // ---- Client side ----

    private fun syncWithHost(host: String, code: String) {
        if (host.isEmpty() || code.isEmpty()) {
            status.text = "Entre l'adresse et le code."
            return
        }
        status.text = "Synchronisation en cours…"
        Thread {
            try {
                val payload = JSONObject()
                    .put("code", code)
                    .put("data", database.exportAll())
                    .toString()
                val bytes = payload.toByteArray(Charsets.UTF_8)
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(host, port), 5000)
                    sock.soTimeout = 10000
                    val out = sock.getOutputStream()
                    val head = "POST /sync HTTP/1.1\r\n" +
                        "Host: $host\r\n" +
                        "Content-Type: application/json\r\n" +
                        "Content-Length: ${bytes.size}\r\n" +
                        "Connection: close\r\n\r\n"
                    out.write(head.toByteArray(Charsets.UTF_8))
                    out.write(bytes)
                    out.flush()

                    val input = sock.getInputStream()
                    val headers = readHeaders(input)
                    if (!headers.lineSequence().first().contains(" 200 ")) {
                        throw IllegalStateException("code refusé")
                    }
                    val reply = String(readBody(input, contentLength(headers)), Charsets.UTF_8)
                    database.importAll(JSONObject(reply))
                }
                runOnUiThread { status.text = "Synchronisé. Les données sont à jour." }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Échec : ${e.message ?: "réseau"}" }
            }
        }.start()
    }

    // ---- Minimal HTTP helpers, no library needed ----

    // Reads bytes until the blank line that ends the headers.
    private fun readHeaders(input: InputStream): String {
        val buffer = ByteArrayOutputStream()
        var last4 = 0
        while (true) {
            val b = input.read()
            if (b == -1) break
            buffer.write(b)
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break
        }
        return String(buffer.toByteArray(), Charsets.UTF_8)
    }

    private fun contentLength(headers: String): Int =
        headers.lineSequence()
            .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
            ?.toIntOrNull() ?: 0

    private fun readBody(input: InputStream, length: Int): ByteArray {
        val out = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(out, read, length - read)
            if (n == -1) break
            read += n
        }
        return out
    }

    private fun writeResponse(output: OutputStream, status: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val reason = if (status == 200) "OK" else "Forbidden"
        val head = "HTTP/1.1 $status $reason\r\n" +
            "Content-Type: application/json; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(head.toByteArray(Charsets.UTF_8))
        output.write(bytes)
        output.flush()
    }

    private fun localAddresses(): List<String> = try {
        java.util.Collections.list(NetworkInterface.getNetworkInterfaces())
            .flatMap { java.util.Collections.list(it.inetAddresses) }
            .filterIsInstance<Inet4Address>()
            .filter { !it.isLoopbackAddress }
            .map { it.hostAddress ?: "" }
            .filter { it.isNotEmpty() }
    } catch (e: Exception) {
        emptyList()
    }

    // ---- Small view helpers, same look as the other screens ----

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(white, 18)
        setPadding(dp(16), dp(16), dp(16), dp(16))
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    private fun pill(value: String, bg: Int, fg: Int) = TextView(this).apply {
        text = value
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(fg)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(dp(18), dp(10), dp(18), dp(10))
        background = rounded(bg, 22)
        isFocusable = true
        isClickable = true
    }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
