package com.goldship
import android.app.AppOpsManager
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

const val NAME = "Gold Ship"
/** Apps cujo nome contenha uma destas palavras nunca são enviados à IA. Editável no app. */
const val DEFAULT_IGNORE = "banco,bank,nubank,itau,bradesco,santander,pix,carteira,wallet,senha,password,authenticator,bitwarden,1password"

val Context.prefs get() = getSharedPreferences("p", Context.MODE_PRIVATE)
fun Context.persona(): String = File(filesDir, "persona.txt").let { f ->
  if (f.exists()) f.readText() else runCatching { assets.open("Gold_Ship.txt").bufferedReader().use { it.readText() } }.getOrDefault("")
}.take(4000)
fun Context.memory(): String = File(filesDir, "memory.txt").let { if (it.exists()) it.readText() else "" }
fun Context.usageAllowed(): Boolean = getSystemService(AppOpsManager::class.java)
  .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED

data class Line(val text: String, val anim: String)

/** A IA da Gold Ship (Gemini). Só recebe texto: o nome do app aberto e o que você escreve para ela. */
object Brain {
  private fun Context.log() = File(filesDir, "history.json")
  @Synchronized fun history(c: Context) = c.log().let { if (it.exists()) JSONArray(it.readText()) else JSONArray() }
  @Synchronized private fun remember(c: Context, lines: List<String>) {
    val all = history(c); lines.forEach { all.put(it) }
    val last = JSONArray(); for (i in maxOf(0, all.length() - 40) until all.length()) last.put(all.get(i))
    c.log().writeText(last.toString())
  }
  private fun text(s: String) = JSONArray().put(JSONObject().put("text", s))

  /** Bloqueante. [event] é o que acabou de acontecer. [anims] são as animações extras que ela pode escolher. */
  fun talk(c: Context, event: String, anims: Set<String>): List<Line> {
    val system = "Você dá vida à Gold Ship, de Umamusume, que vive na tela do celular do Treinador e anda por ela. " +
      "Ela tem personalidade, jeito de falar e memória PRÓPRIOS. Português do Brasil, sem emojis, sem repetir conversas anteriores. " +
      "Não invente fatos oficiais. Você sabe o NOME do app aberto e, só quando vier no pedido, o texto visível da tela; fora isso não finja saber o que o Treinador está fazendo. Nunca repita na fala dados pessoais (senhas, números, e-mails, mensagens privadas); comente de forma geral.\n" +
      "## $NAME\n${c.persona()}\nMemória de $NAME:\n${c.memory()}\n" +
      "Responda só com JSON: {\"falas\":[{\"texto\":\"fala\",\"animacao\":\"falar\"}],\"memoria\":\"fato novo importante\"}. " +
      "De 1 a 3 falas, cada uma com até duas frases. Em animacao use \"falar\" na maioria das vezes; para uma emoção forte pode usar: ${anims.joinToString()}. " +
      "Em memoria escreva só se aprendeu algo importante; pode ficar vazio."
    val h = history(c)
    val past = (maxOf(0, h.length() - 16) until h.length()).joinToString("\n") { h.getString(it) }
    val body = JSONObject().put("system_instruction", JSONObject().put("parts", text(system)))
      .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", text("Conversa até agora:\n$past\n\nAgora: $event"))))
      .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
    var code = 0
    var reply = ""
    for (model in listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite")) {
      val con = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection
      con.requestMethod = "POST"; con.doOutput = true; con.connectTimeout = 10000; con.readTimeout = 30000
      con.setRequestProperty("Content-Type", "application/json")
      con.setRequestProperty("x-goog-api-key", c.prefs.getString("key", "")!!)
      con.outputStream.use { it.write(body.toString().toByteArray()) }
      code = con.responseCode
      if (code == 200) { reply = con.inputStream.bufferedReader().use { it.readText() }; break }
      if (code != 429 && code != 404 && code != 503) break
    }
    check(code == 200) { if (code == 429) "Acabou o limite grátis por agora." else "Erro da IA: $code. Confira a chave." }
    val parts = JSONObject(reply).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
    val json = JSONObject((0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }.trim())
    val talks = json.getJSONArray("falas")
    val lines = (0 until talks.length()).map { talks.getJSONObject(it) }
      .map { Line(it.getString("texto"), it.optString("animacao", "falar").let { a -> if (a in anims) a else "falar" }) }
      .filter { it.text.isNotBlank() }
    json.optString("memoria").takeIf { it.isNotBlank() }?.let { File(c.filesDir, "memory.txt").writeText((c.memory() + it + "\n").takeLast(1500)) }
    remember(c, listOf("Evento: $event") + lines.map { "$NAME: ${it.text}" })
    return lines
  }
}
