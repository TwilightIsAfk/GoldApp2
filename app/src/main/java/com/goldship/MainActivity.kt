package com.goldship
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import java.io.File

class MainActivity : Activity() {
  private lateinit var box: LinearLayout

  override fun onCreate(b: Bundle?) { super.onCreate(b) }
  override fun onResume() { super.onResume(); build() }
  private fun label(s: String) { box.addView(TextView(this).apply { text = s; textSize = 15f; setPadding(0, 24, 0, 8) }) }
  private fun button(s: String, f: () -> Unit) { box.addView(Button(this).apply { text = s; setOnClickListener { f() } }) }
  private fun field(value: String, tip: String) = EditText(this).apply { setText(value); hint = tip; box.addView(this) }
  private fun slider(title: String, key: String, def: Int, max: Int) {
    val v = prefs.getInt(key, def)
    val t = TextView(this).apply { text = "$title Atual: $v"; textSize = 15f; setPadding(0, 24, 0, 8) }
    box.addView(t)
    box.addView(SeekBar(this).apply {
      this.max = max; progress = v
      setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { t.text = "$title Atual: $p" }
        override fun onStartTrackingTouch(s: SeekBar) {}
        override fun onStopTrackingTouch(s: SeekBar) { prefs.edit().putInt(key, s.progress).apply() }
      })
    })
  }
  private fun build() {
    box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 24, 40, 40) }
    setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(box) })
    label("$NAME. A IA é online (Gemini): o que você diz a ela, o NOME do app aberto e, se você ligar a leitura da tela, o texto visível dela vão para o Google.")
    val key = field(prefs.getString("key", "")!!, "Sua chave da API Gemini")
    key.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
    button("Salvar chave") { prefs.edit().putString("key", key.text.toString().trim()).apply(); Toast.makeText(this, "Chave salva", Toast.LENGTH_SHORT).show() }

    label(if (usageAllowed()) "Ver qual app está aberto: LIGADO" else "Ver qual app está aberto: DESLIGADO (sem isso ela não comenta seus apps)")
    button("Permitir ver qual app está aberto") { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    slider("Conversa sozinha a cada quantos minutos (0 = nunca).", "interval", 5, 30)
    slider("Comenta o app que você abriu, no mínimo a cada quantos minutos (0 = nunca).", "appGap", 2, 30)
    box.addView(CheckBox(this).apply {
      text = "Continuar andando enquanto fala"
      isChecked = prefs.getBoolean("walkTalk", false)
      setOnCheckedChangeListener { _, c -> prefs.edit().putBoolean("walkTalk", c).apply() }
    })
    label(if (ScreenReader.instance != null) "Leitura da tela (acessibilidade): LIGADA" else "Leitura da tela (acessibilidade): DESLIGADA")
    button("Ligar o serviço de acessibilidade") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    label("Se o Android bloquear (\"configuração restrita\"): Configurações > Apps > Gold Ship > menu de 3 pontos > Permitir configurações restritas. Depois volte e ligue.")
    box.addView(CheckBox(this).apply {
      text = "Deixar ela ler o texto da tela (vai para o Google). Senhas e campos de digitação são ignorados."
      isChecked = prefs.getBoolean("screen", false)
      setOnCheckedChangeListener { _, c -> prefs.edit().putBoolean("screen", c).apply() }
    })
    label("Apps ignorados (palavras separadas por vírgula, no nome ou no pacote). Esses nunca são enviados à IA.")
    val ignore = field(prefs.getString("ignore", DEFAULT_IGNORE)!!, "banco,senha,...")
    button("Salvar lista") { prefs.edit().putString("ignore", ignore.text.toString()).apply(); Toast.makeText(this, "Lista salva", Toast.LENGTH_SHORT).show() }

    button("Mostrar na tela") {
      if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
      else { requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1); startForegroundService(Intent(this, GoldShip::class.java)) }
    }
    button("Parar (esconder da tela)") { startForegroundService(Intent(this, GoldShip::class.java).setAction("stop")) }
    button("Conversar agora (com ela na tela)") { GoldShip.chatNow() }

    label("Personalidade e memória")
    button("Escolher arquivo TXT de personalidade") {
      startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("text/*").addCategory(Intent.CATEGORY_OPENABLE), 1)
    }
    button("Voltar à personalidade padrão") { File(filesDir, "persona.txt").delete(); Toast.makeText(this, "Padrão restaurado", Toast.LENGTH_SHORT).show() }
    button("Ver memória") {
      AlertDialog.Builder(this).setMessage(memory().ifEmpty { "-" }).setPositiveButton("OK", null)
        .setNegativeButton("Apagar") { _, _ -> File(filesDir, "memory.txt").delete() }.show()
    }
  }
  override fun onActivityResult(code: Int, result: Int, data: Intent?) {
    val uri = data?.data ?: return
    if (result != RESULT_OK || code != 1) return
    val ok = runCatching { contentResolver.openInputStream(uri)!!.use { i -> File(filesDir, "persona.txt").outputStream().use { i.copyTo(it) } } }.isSuccess
    Toast.makeText(this, if (ok) "Personalidade salva" else "Não consegui ler o arquivo", Toast.LENGTH_SHORT).show()
  }
}
