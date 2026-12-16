package com.goldship
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** Só lê a tela quando o GoldShip pede (e só se você ligou a opção no app). Não guarda nada. */
class ScreenReader : AccessibilityService() {
  companion object {
    var instance: ScreenReader? = null
    /** Pacote e texto visível da janela ativa; null se não der para ler. */
    fun snapshot(): Pair<String, String>? = instance?.read()
    private val digits = Regex("\\d[\\d .\\-]{6,}\\d")
    private val email = Regex("[\\w.+\\-]+@[\\w\\-]+\\.[\\w.]+")
  }
  override fun onServiceConnected() { instance = this }
  override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
  override fun onDestroy() { instance = null; super.onDestroy() }
  override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
  override fun onInterrupt() {}

  private fun read(): Pair<String, String>? {
    val root = rootInActiveWindow ?: return null
    val pkg = root.packageName?.toString() ?: return null
    val out = StringBuilder()
    walk(root, out, 0)
    val text = out.toString().replace(email, "[email]").replace(digits, "[número]").take(1500)
    return pkg to text
  }
  private fun walk(n: AccessibilityNodeInfo?, out: StringBuilder, depth: Int) {
    if (n == null || out.length > 1500 || depth > 30 || !n.isVisibleToUser) return
    // Senhas e campos onde você digita (mensagens, buscas) nunca são lidos.
    if (!n.isPassword && !n.isEditable) {
      val t = (n.text ?: n.contentDescription)?.toString()?.trim()
      if (!t.isNullOrEmpty() && t.length < 300) out.append(t).append(" | ")
    }
    for (i in 0 until n.childCount) walk(n.getChild(i), out, depth + 1)
  }
}
