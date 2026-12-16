package com.goldship
import android.app.*
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.view.*
import android.view.WindowManager.LayoutParams
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

class GoldShip : Service() {
  companion object {
    private var instance: GoldShip? = null
    fun chatNow() { instance?.autonomous() }
    /** Animações extras que a IA pode escolher (só as que existirem nos assets). */
    private val reactions = listOf("gritar", "comemorar", "acenar", "apaixonada", "chorar", "dancar")
  }
  private val handler = Handler(Looper.getMainLooper())
  private val wm by lazy { getSystemService(WindowManager::class.java) }
  private val gifs by lazy { (assets.list("gifs") ?: emptyArray()).map { it.removeSuffix(".gif") }.toSet() }
  private val size by lazy { dp(130) }
  private var root: FrameLayout? = null
  private var img: ImageView? = null
  private var at: LayoutParams? = null
  private var balloon: TextView? = null
  private var box: EditText? = null
  private var busy = false
  private var speaking = false
  private var dragging = false
  private var walking = false
  private var running = false
  private var current = ""
  private var talkAnim = "falar"
  private var px = 0f
  private var py = 0f
  private var tx = 0f
  private var ty = 0f
  private var pauseUntil = 0L
  private var lastApp = ""
  private var lastLabel = ""
  private var appSince = 0L
  private var lastComment = 0L

  private val tick = object : Runnable { override fun run() { step(); handler.postDelayed(this, 40) } }
  private val watcher = object : Runnable { override fun run() { watch(); handler.postDelayed(this, 3000) } }
  private val timer = object : Runnable {
    override fun run() {
      if (getSystemService(PowerManager::class.java).isInteractive && box == null) autonomous()
      schedule()
    }
  }
  private fun schedule() {
    handler.removeCallbacks(timer)
    val minutes = prefs.getInt("interval", 5)
    if (minutes > 0) handler.postDelayed(timer, minutes * 60_000L)
  }
  override fun onBind(i: Intent?) = null
  override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
    instance = this
    getSystemService(NotificationManager::class.java)
      .createNotificationChannel(NotificationChannel("gs", NAME, NotificationManager.IMPORTANCE_LOW))
    val stop = PendingIntent.getService(this, 1, Intent(this, GoldShip::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
    val n = Notification.Builder(this, "gs").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(NAME)
      .addAction(Notification.Action.Builder(null, "Fechar", stop).build()).build()
    if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
    if (i?.action == "stop" || !Settings.canDrawOverlays(this)) { clear(); stopSelf(); return START_NOT_STICKY }
    clear(); add()
    schedule()
    handler.post(tick)
    handler.postDelayed(watcher, 3000)
    return START_STICKY
  }
  private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

  // ---------- animação ----------
  private fun gif(name: String) {
    val n = if (name in gifs) name else "parada"
    if (n == current) return
    val v = img ?: return
    runCatching {
      val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(assets, "gifs/$n.gif"))
      if (d is AnimatedImageDrawable) { d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE; d.start() }
      v.setImageDrawable(d); current = n
    }
  }
  /** Os sprites originais olham para a ESQUERDA; espelhamos para andar para a direita. */
  private fun face(right: Boolean) { img?.scaleX = if (right) -1f else 1f }

  private fun pickTarget() {
    val w = resources.displayMetrics.widthPixels
    val h = resources.displayMetrics.heightPixels
    tx = Random.nextInt(0, maxOf(1, w - size)).toFloat()
    ty = Random.nextInt(h / 8, maxOf(h / 8 + 1, h - size - dp(48))).toFloat()
    running = Random.nextInt(100) < 15
    walking = true
  }
  /** Roda a cada 40 ms: anda até um ponto aleatório, para um pouco, escolhe outro. */
  private fun step() {
    val p = at ?: return
    val v = root ?: return
    if (dragging) return
    val now = SystemClock.uptimeMillis()
    val canMove = box == null && (!speaking || prefs.getBoolean("walkTalk", false))
    if (walking && canMove) {
      val dx = tx - px
      val dy = ty - py
      val d = hypot(dx, dy)
      val speed = dp(if (running) 4 else 2).toFloat()
      if (d <= speed) {
        px = tx; py = ty; walking = false; running = false
        pauseUntil = now + 2500 + Random.nextLong(7000)
      } else {
        px += dx / d * speed; py += dy / d * speed
        if (abs(dx) > 2f) face(dx > 0)
      }
      p.x = px.toInt(); p.y = py.toInt()
      wm.updateViewLayout(v, p)
      balloon?.let { place(it) }
    } else if (!walking && canMove && now >= pauseUntil) pickTarget()
    gif(when {
      walking && canMove -> if (running) "correr" else "andar"
      speaking -> talkAnim
      else -> "parada"
    })
  }

  // ---------- janela da personagem ----------
  private fun add() {
    val r = FrameLayout(this)
    val i = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    r.addView(i, FrameLayout.LayoutParams(-1, -1))
    val p = LayoutParams(size, size, LayoutParams.TYPE_APPLICATION_OVERLAY, LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
    p.gravity = Gravity.TOP or Gravity.START
    px = dp(20).toFloat(); py = (resources.displayMetrics.heightPixels / 2).toFloat()
    p.x = px.toInt(); p.y = py.toInt()
    root = r; img = i; at = p; current = ""
    pauseUntil = SystemClock.uptimeMillis() + 1500
    gif("parada")
    val taps = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
      override fun onDoubleTap(e: MotionEvent): Boolean { ask(); return true }
    })
    var dx = 0f
    var dy = 0f
    r.setOnTouchListener { _, e ->
      taps.onTouchEvent(e)
      when (e.action) {
        MotionEvent.ACTION_DOWN -> { dx = p.x - e.rawX; dy = p.y - e.rawY }
        MotionEvent.ACTION_MOVE -> {
          dragging = true; walking = false
          p.x = (dx + e.rawX).toInt(); p.y = (dy + e.rawY).toInt()
          px = p.x.toFloat(); py = p.y.toFloat()
          wm.updateViewLayout(r, p)
          balloon?.let { place(it) }
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          if (dragging) pauseUntil = SystemClock.uptimeMillis() + 3000
          dragging = false
        }
      }
      true
    }
    wm.addView(r, p)
  }
  private fun place(v: View) {
    val p = at ?: return
    val lp = v.layoutParams as LayoutParams
    lp.x = (p.x + size / 2 - v.width / 2).coerceIn(0, maxOf(0, resources.displayMetrics.widthPixels - v.width))
    lp.y = maxOf(0, p.y - v.height)
    wm.updateViewLayout(v, lp)
  }
  private fun style(v: TextView) {
    v.textSize = 14f; v.setTextColor(Color.BLACK); v.setHintTextColor(Color.GRAY)
    v.setPadding(dp(12), dp(8), dp(12), dp(8))
    v.background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(16).toFloat() }
  }
  private fun hush() {
    balloon?.let { runCatching { wm.removeView(it) } }
    balloon = null; speaking = false
  }
  private fun say(text: String, anim: String) {
    hush()
    val v = TextView(this).apply { this.text = text; maxWidth = dp(230); style(this) }
    val lp = LayoutParams(-2, -2, LayoutParams.TYPE_APPLICATION_OVERLAY,
      LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT)
    lp.gravity = Gravity.TOP or Gravity.START; lp.alpha = 0.92f
    wm.addView(v, lp)
    balloon = v; speaking = true; talkAnim = if (anim in gifs) anim else "falar"
    v.post { if (v.isAttachedToWindow) place(v) }
  }
  private fun ask() {
    val p = at ?: return
    closeBox()
    val v = EditText(this).apply {
      style(this); hint = "Falar com $NAME"
      inputType = android.text.InputType.TYPE_CLASS_TEXT
      imeOptions = EditorInfo.IME_ACTION_SEND
      setOnEditorActionListener { view, action, _ ->
        if (action != EditorInfo.IME_ACTION_SEND) false else {
          val q = view.text.toString().trim(); closeBox()
          if (q.isNotEmpty()) request("O Treinador disse para $NAME: \"$q\". Responda a ele.")
          true
        }
      }
      setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) { closeBox(); true } else false }
    }
    val lp = LayoutParams(dp(250), -2, LayoutParams.TYPE_APPLICATION_OVERLAY,
      LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT)
    lp.gravity = Gravity.TOP or Gravity.START
    lp.x = p.x.coerceIn(0, maxOf(0, resources.displayMetrics.widthPixels - dp(250)))
    lp.y = minOf(p.y + size, resources.displayMetrics.heightPixels * 45 / 100)
    wm.addView(v, lp); box = v
    v.postDelayed({ v.requestFocus(); getSystemService(InputMethodManager::class.java).showSoftInput(v, 0) }, 250)
  }
  private fun closeBox() { box?.let { runCatching { wm.removeView(it) } }; box = null }

  // ---------- conversa ----------
  fun autonomous() {
    val extra = if (lastApp.isNotEmpty() && !ignored(lastApp, lastLabel))
      " O app aberto agora é \"$lastLabel\", há ${(SystemClock.elapsedRealtime() - appSince) / 60000} minutos." else ""
    request("Passou um tempo. Puxe assunto ou faça alguma bobagem, sem esperar o Treinador.$extra${screenText()}")
  }
  private fun request(event: String) {
    if (prefs.getString("key", "")!!.isEmpty()) {
      say("Cole a chave da API no aplicativo.", "falar")
      handler.postDelayed({ hush() }, 6000)
      return
    }
    if (busy) return
    busy = true
    val anims = reactions.filter { it in gifs }.toSet()
    Thread {
      val result = runCatching { Brain.talk(applicationContext, event, anims) }
      handler.post {
        result.onSuccess { play(it) }.onFailure {
          busy = false
          say(if (it is IllegalStateException) it.message!! else "Não consegui falar com a IA.", "falar")
          handler.postDelayed({ hush() }, 6000)
        }
      }
    }.start()
  }
  /** Mostra uma fala por vez, com a animação de fala enquanto o balão está na tela. */
  private fun play(lines: List<Line>) {
    var wait = 0L
    for (line in lines) {
      val length = 2500L + 60L * line.text.length
      handler.postDelayed({ say(line.text, line.anim) }, wait)
      handler.postDelayed({ hush() }, wait + length)
      wait += length + 200
    }
    handler.postDelayed({ busy = false }, wait)
  }

  // ---------- reação aos apps ----------
  private fun foreground(): String? {
    val um = getSystemService(UsageStatsManager::class.java)
    val now = System.currentTimeMillis()
    val events = um.queryEvents(now - 10_000, now)
    val e = UsageEvents.Event()
    var last: String? = null
    while (events.hasNextEvent()) {
      events.getNextEvent(e)
      if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last = e.packageName
    }
    return last
  }
  private fun label(pkg: String): String = runCatching {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
  }.getOrDefault(pkg)
  private fun home(): String? = runCatching {
    packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
  }.getOrNull()
  private fun ignored(pkg: String, label: String): Boolean {
    if (pkg == packageName || pkg == home() || pkg.startsWith("com.android.systemui") || pkg.contains("launcher")) return true
    val words = prefs.getString("ignore", DEFAULT_IGNORE)!!.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    return words.any { pkg.lowercase().contains(it) || label.lowercase().contains(it) }
  }
  private fun watch() {
    if (!usageAllowed() || !getSystemService(PowerManager::class.java).isInteractive) return
    val pkg = foreground() ?: return
    if (pkg == lastApp) return
    lastApp = pkg; lastLabel = label(pkg); appSince = SystemClock.elapsedRealtime()
    val gap = prefs.getInt("appGap", 2) * 60_000L
    if (gap == 0L || box != null || ignored(pkg, lastLabel)) return
    if (SystemClock.elapsedRealtime() - lastComment < gap) return
    lastComment = SystemClock.elapsedRealtime()
    // Espera a tela carregar para ler o texto visível (se você ligou essa opção).
    handler.postDelayed({
      val seen = screenText()
      request("O Treinador acabou de abrir o app \"$lastLabel\". Comente em uma ou duas frases, do seu jeito." +
        if (seen.isEmpty()) " Você só sabe o nome do app, não o que aparece na tela." else seen)
    }, 2500)
  }
  /** Texto visível da tela, só se a opção estiver ligada, o serviço ativo e o app não estiver na lista de ignorados. */
  private fun screenText(): String {
    if (!prefs.getBoolean("screen", false)) return ""
    val (pkg, text) = ScreenReader.snapshot() ?: return ""
    if (text.isBlank() || ignored(pkg, label(pkg))) return ""
    return " Texto visível na tela (pode estar incompleto e bagunçado): \"$text\". Comente de forma geral, sem repetir dados pessoais."
  }

  private fun clear() {
    handler.removeCallbacksAndMessages(null); busy = false; closeBox(); hush()
    root?.let { runCatching { wm.removeView(it) } }
    root = null; img = null; at = null; walking = false; current = ""
  }
  override fun onDestroy() { clear(); instance = null }
}
