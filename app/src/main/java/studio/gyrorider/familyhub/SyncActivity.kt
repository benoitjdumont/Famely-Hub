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
    private val ink = 0xFF1E1E1E.toInt()
    private val muted = 0xFF7A7A7A.toInt()
    private val blue = 0xFF2B2B2B.toInt()
    private val canvas = 0xFFF7F7F5.toInt()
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
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(20))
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
            "Démarre l'hôte, puis laisse cet écran ouvert. Les autres appareils se connectent avec l'adresse et le code.",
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
        root.addView(hostCard)
        root.addView(space(14))

        // Client card.
        val clientCard = card()
        clientCard.addView(label("Rejoindre un appareil", 16, ink, true))
        clientCard.addView(label("Tape l'adresse affichée sur l'hôte, par exemple 192.168.1.20.", 13, muted))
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
        root.addView(clientCard)
        root.addView(space(14))

        // Calendar accounts: optional, nothing is connected until one is saved here.
        val accountCard = card()
        accountCard.addView(label("Comptes du calendrier (facultatif)", 16, ink, true))
        accountCard.addView(label(
            "Pour iCloud : ton identifiant Apple et un mot de passe propre à l'application, créé dans les réglages de ton compte Apple. Il est gardé chiffré sur cet appareil.",
            13, muted
        ))
        accountCard.addView(space(10))
        val accountStatus = label("", 13, muted)
        fun showAccountStatus() {
            accountStatus.text = if (CalendarAccounts.isIcloudSaved(this)) {
                "iCloud : enregistré pour ${CalendarAccounts.icloudId(this)}. La lecture du calendrier n'est pas encore branchée."
            } else {
                "iCloud : non connecté."
            }
        }
        val appleId = EditText(this).apply {
            hint = "Identifiant Apple"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setText(CalendarAccounts.icloudId(this@SyncActivity))
        }
        val appPassword = EditText(this).apply {
            hint = "Mot de passe de l'application"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        accountCard.addView(appleId)
        accountCard.addView(appPassword)
        accountCard.addView(space(12))
        accountCard.addView(pill("Enregistrer iCloud", blue, white).apply {
            setOnClickListener {
                val id = appleId.text.toString().trim()
                val password = appPassword.text.toString().trim()
                if (id.isEmpty() || password.isEmpty()) {
                    accountStatus.text = "Entre l'identifiant et le mot de passe de l'application."
                } else if (CalendarAccounts.saveIcloud(this@SyncActivity, id, password)) {
                    appPassword.setText("")
                    showAccountStatus()
                } else {
                    accountStatus.text = "Impossible d'enregistrer ces informations sur cet appareil."
                }
            }
        })
        accountCard.addView(space(10))
        accountCard.addView(pill("Retirer iCloud", white, ink).apply {
            setOnClickListener {
                CalendarAccounts.clearIcloud(this@SyncActivity)
                appleId.setText("")
                appPassword.setText("")
                showAccountStatus()
            }
        })
        accountCard.addView(space(10))
        accountCard.addView(accountStatus)
        accountCard.addView(space(6))
        accountCard.addView(label("Google et Outlook : à venir, avec une connexion sécurisée.", 12, muted))
        showAccountStatus()
        root.addView(accountCard)
        root.addView(space(14))

        status = label("", 14, muted)
        root.addView(status)

        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(canvas)
            addView(root)
        }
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
