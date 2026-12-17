package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.R
import com.example.bot.BotLogEntry
import com.example.bot.BotRuntimeStatus
import com.example.bot.EngineSnapshot
import com.example.bot.GuildJoinState
import com.example.bot.LogLevel
import kotlin.math.abs

class FloatingOverlayController(
    private val context: Context,
    private val onStartEngine: () -> Unit,
    private val onStopEngine: () -> Unit,
    private val onToggleMusic: () -> Unit,
    private val onMinimize: () -> Unit,
    private val onExpand: () -> Unit,
    private val onClose: () -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var rootView: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var isShowingMinimized: Boolean = false

    // Expanded view refs
    private var expandedPanelContainer: LinearLayout? = null
    private var musicHeaderBtn: TextView? = null
    private var guildStatusBadge: TextView? = null
    private var activityStatusBadge: TextView? = null
    private var squadStatusBadge: TextView? = null
    private var glorySummaryText: TextView? = null
    private var consoleHeaderCount: TextView? = null
    private var consoleScrollView: ScrollView? = null
    private var consoleLogsContainer: LinearLayout? = null
    private var consoleEmptyView: TextView? = null
    private var lastRenderedLogSignature: String = ""
    private var startActionBtn: TextView? = null
    private var stopActionBtn: TextView? = null

    // Minimized bubble refs
    private var bubbleContainer: FrameLayout? = null
    private var bubbleRingBg: GradientDrawable? = null
    private var bubbleDotView: View? = null

    private var lastX: Int = dp(14)
    private var lastY: Int = dp(150)

    fun showOrUpdate(snapshot: EngineSnapshot) {
        if (!Settings.canDrawOverlays(context)) {
            dismiss()
            return
        }
        val wantMinimized = snapshot.floatingMinimized
        if (rootView == null || isShowingMinimized != wantMinimized) {
            dismissViewOnly()
            isShowingMinimized = wantMinimized
            attachView(wantMinimized)
        }
        bindSnapshot(snapshot)
    }

    fun dismiss() {
        dismissViewOnly()
    }

    private fun dismissViewOnly() {
        val current = rootView ?: return
        try {
            windowManager.removeViewImmediate(current)
        } catch (_: Exception) {
            try {
                windowManager.removeView(current)
            } catch (_: Exception) {
            }
        }
        rootView = null
        expandedPanelContainer = null
        musicHeaderBtn = null
        guildStatusBadge = null
        activityStatusBadge = null
        squadStatusBadge = null
        glorySummaryText = null
        consoleHeaderCount = null
        consoleScrollView = null
        consoleLogsContainer = null
        consoleEmptyView = null
        lastRenderedLogSignature = ""
        startActionBtn = null
        stopActionBtn = null
        bubbleContainer = null
        bubbleRingBg = null
        bubbleDotView = null
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun attachView(minimized: Boolean) {
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = lastX
            y = lastY
        }

        val view = if (minimized) buildBubbleView(lp) else buildExpandedPanel(lp)
        try {
            windowManager.addView(view, lp)
            rootView = view
            params = lp
        } catch (_: Exception) {
            rootView = null
            params = null
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeDraggable(target: View, lp: WindowManager.LayoutParams, onTap: (() -> Unit)? = null) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        target.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = lp.x
                    initialY = lp.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                    }
                    lp.x = (initialX + dx).coerceAtLeast(0)
                    lp.y = (initialY + dy).coerceAtLeast(dp(24))
                    lastX = lp.x
                    lastY = lp.y
                    try {
                        windowManager.updateViewLayout(rootView ?: target, lp)
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved && onTap != null) {
                        onTap()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun buildBubbleView(lp: WindowManager.LayoutParams): View {
        val sizePx = dp(62)
        val ringDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#0B0306"))
            setStroke(dp(3), Color.parseColor("#FF173A"))
        }
        bubbleRingBg = ringDrawable

        val container = FrameLayout(context).apply {
            layoutParams = WindowManager.LayoutParams(sizePx, sizePx)
            background = ringDrawable
            elevation = dp(10).toFloat()
            contentDescription = context.getString(R.string.btn_floating_toggle)
        }

        val avatarSize = dp(48)
        val avatar = ImageView(context).apply {
            setImageResource(R.drawable.hunter_app_icon_1797475130007)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }
        container.addView(
            avatar,
            FrameLayout.LayoutParams(avatarSize, avatarSize, Gravity.CENTER),
        )

        val dotSize = dp(14)
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF173A"))
                setStroke(dp(2), Color.parseColor("#0B0306"))
            }
        }
        bubbleDotView = dot
        container.addView(
            dot,
            FrameLayout.LayoutParams(dotSize, dotSize, Gravity.BOTTOM or Gravity.END).apply {
                marginEnd = dp(3)
                bottomMargin = dp(3)
            },
        )

        bubbleContainer = container
        makeDraggable(container, lp, onTap = onExpand)
        return container
    }

    private fun buildExpandedPanel(lp: WindowManager.LayoutParams): View {
        val panelBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(Color.parseColor("#F40B0306"))
            setStroke(dp(2), Color.parseColor("#FF173A"))
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBg
            elevation = dp(14).toFloat()
            setPadding(dp(12), dp(10), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(dp(288), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        expandedPanelContainer = root

        // Drag handle header with icon, HUNTER GLORY title, Music (♪), Minimize (-), Cut (X)
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        val iconView = ImageView(context).apply {
            setImageResource(R.drawable.hunter_app_icon_1797475130007)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            contentDescription = context.getString(R.string.brand_header)
        }
        headerRow.addView(iconView, LinearLayout.LayoutParams(dp(28), dp(28)))

        val titleView = TextView(context).apply {
            text = "HUNTER GLORY"
            setTextColor(Color.parseColor("#FF3D5E"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), 0, dp(4), 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headerRow.addView(
            titleView,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )

        val musicBtn = createHeaderChipButton(
            symbol = "♪",
            bgHex = "#2A0812",
            borderHex = "#FFB800",
            textHex = "#FFB800",
            desc = context.getString(R.string.btn_music_toggle),
        ) { onToggleMusic() }
        musicHeaderBtn = musicBtn
        headerRow.addView(
            musicBtn,
            LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(5) },
        )

        val minBtn = createHeaderChipButton(
            symbol = "—",
            bgHex = "#1A0A12",
            borderHex = "#00E5FF",
            textHex = "#00E5FF",
            desc = "Minimize to side",
        ) { onMinimize() }
        headerRow.addView(
            minBtn,
            LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(5) },
        )

        val closeBtn = createHeaderChipButton(
            symbol = "✕",
            bgHex = "#3E0614",
            borderHex = "#FF173A",
            textHex = "#FF6B86",
            desc = "Close floating",
        ) { onClose() }
        headerRow.addView(closeBtn, LinearLayout.LayoutParams(dp(34), dp(34)))

        makeDraggable(headerRow, lp)
        root.addView(headerRow)

        // Guild Join Status Row
        val guildRow = createStatusRow("GUILD:")
        guildStatusBadge = guildRow.second
        root.addView(
            guildRow.first,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(8) },
        )

        // FF Activity Row
        val actRow = createStatusRow("FF BOT:")
        activityStatusBadge = actRow.second
        root.addView(
            actRow.first,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(5) },
        )

        // Squad Invite / Join & Auto-Start Row
        val sqRow = createStatusRow("SQUAD:")
        squadStatusBadge = sqRow.second
        root.addView(
            sqRow.first,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(5) },
        )

        // Live Match & Glory Summary
        val gloryInfo = TextView(context).apply {
            text = "Live: 0 | Done: 0 | +0 Glory"
            setTextColor(Color.parseColor("#FFB800"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#1D080F"))
                setStroke(dp(1), Color.parseColor("#5A1427"))
            }
        }
        glorySummaryText = gloryInfo
        root.addView(
            gloryInfo,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(7) },
        )

        // Live Protocol Console Panel (mirrors ConsoleScreen inside floating overlay)
        val consoleBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#E6070204"))
                setStroke(dp(1), Color.parseColor("#471425"))
            }
        }
        val consoleHdr = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        val consoleTitle = TextView(context).apply {
            text = "LIVE CONSOLE"
            setTextColor(Color.parseColor("#00F0FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.MONOSPACE
        }
        val consoleCount = TextView(context).apply {
            text = "(0)"
            setTextColor(Color.parseColor("#D6A8B2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.END
        }
        consoleHeaderCount = consoleCount
        consoleHdr.addView(consoleTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        consoleHdr.addView(consoleCount, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        consoleBox.addView(consoleHdr)

        val logScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            isNestedScrollingEnabled = true
        }
        consoleScrollView = logScroll

        val logList = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        consoleLogsContainer = logList

        val emptyTv = TextView(context).apply {
            text = "No logs yet — tap START"
            setTextColor(Color.parseColor("#8F5C6A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(4), 0, dp(2))
        }
        consoleEmptyView = emptyTv
        logList.addView(emptyTv)

        logScroll.addView(logList)
        consoleBox.addView(
            logScroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(106),
            ).apply { topMargin = dp(4) },
        )
        root.addView(
            consoleBox,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(7) },
        )

        // Side-by-Side START and OFF Control Buttons
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(8) }
        }

        val startBtn = TextView(context).apply {
            text = "▶ START"
            setTextColor(Color.parseColor("#050203"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(9), dp(8), dp(9))
            setOnClickListener { onStartEngine() }
        }
        startActionBtn = startBtn
        btnRow.addView(
            startBtn,
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) },
        )

        val stopBtn = TextView(context).apply {
            text = "■ OFF"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(9), dp(8), dp(9))
            setOnClickListener { onStopEngine() }
        }
        stopActionBtn = stopBtn
        btnRow.addView(
            stopBtn,
            LinearLayout.LayoutParams(0, dp(44), 1f),
        )

        root.addView(btnRow)
        return root
    }

    private fun createHeaderChipButton(
        symbol: String,
        bgHex: String,
        borderHex: String,
        textHex: String,
        desc: String,
        onClick: () -> Unit,
    ): TextView {
        return TextView(context).apply {
            text = symbol
            setTextColor(Color.parseColor(textHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            contentDescription = desc
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor(bgHex))
                setStroke(dp(1), Color.parseColor(borderHex))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createStatusRow(label: String): Pair<LinearLayout, TextView> {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#19070D"))
            }
        }
        val title = TextView(context).apply {
            text = label
            setTextColor(Color.parseColor("#D6A8B2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val badge = TextView(context).apply {
            text = "OFFLINE"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(3), dp(7), dp(3))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        row.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.72f))
        row.addView(badge, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.48f))
        return row to badge
    }

    private fun bindSnapshot(snapshot: EngineSnapshot) {
        val activityVisual = computeLiveActivityVisual(snapshot)
        val guildVisual = computeGuildJoinVisual(snapshot.guildJoinState)
        val squadVisual = computeSquadVisual(snapshot)

        // Bubble mode updates
        bubbleRingBg?.setStroke(dp(3), Color.parseColor(if (snapshot.isRunning) activityVisual.borderHex else "#FF173A"))
        (bubbleDotView?.background as? GradientDrawable)?.setColor(Color.parseColor(activityVisual.accentHex))

        // Music header button state
        musicHeaderBtn?.apply {
            text = if (snapshot.config.musicEnabled) "♪" else "🔇"
            setTextColor(Color.parseColor(if (snapshot.config.musicEnabled) "#FFB800" else "#8F5C6A"))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor(if (snapshot.config.musicEnabled) "#2A0812" else "#16060B"))
                setStroke(dp(1), Color.parseColor(if (snapshot.config.musicEnabled) "#FFB800" else "#5A1427"))
            }
        }

        // Expanded mode updates
        guildStatusBadge?.apply {
            text = guildVisual.text
            setTextColor(Color.parseColor(guildVisual.accentHex))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor(guildVisual.bgHex))
                setStroke(dp(1), Color.parseColor(guildVisual.accentHex))
            }
        }

        activityStatusBadge?.apply {
            text = activityVisual.text
            setTextColor(Color.parseColor(activityVisual.accentHex))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor(activityVisual.bgHex))
                setStroke(dp(1), Color.parseColor(activityVisual.accentHex))
            }
        }

        squadStatusBadge?.apply {
            text = squadVisual.text
            setTextColor(Color.parseColor(squadVisual.accentHex))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor(squadVisual.bgHex))
                setStroke(dp(1), Color.parseColor(squadVisual.accentHex))
            }
        }

        val targetLabel = formatCompactGlory(snapshot.config.targetGlory)
        glorySummaryText?.text = "Live: ${snapshot.liveMatches} | Done: ${snapshot.totalMatchesCompleted} | +${snapshot.sessionGlory}/$targetLabel"

        bindConsoleLogs(snapshot.logs)

        (expandedPanelContainer?.background as? GradientDrawable)?.setStroke(
            dp(2),
            Color.parseColor(if (snapshot.isRunning) activityVisual.accentHex else "#FF173A"),
        )

        startActionBtn?.apply {
            isEnabled = !snapshot.isRunning && !snapshot.isStopping
            alpha = if (isEnabled) 1f else 0.42f
            text = "▶ START"
            setTextColor(Color.parseColor("#050203"))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#00D676"))
                setStroke(dp(1), Color.parseColor("#00FF94"))
            }
        }

        stopActionBtn?.apply {
            isEnabled = snapshot.isRunning && !snapshot.isStopping
            alpha = if (isEnabled) 1f else 0.45f
            text = if (snapshot.isStopping) "..." else "■ OFF"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#FF173A"))
                setStroke(dp(1), Color.parseColor("#FF7A94"))
            }
        }
    }

    private fun bindConsoleLogs(logs: List<BotLogEntry>) {
        val container = consoleLogsContainer ?: return
        consoleHeaderCount?.text = "(${logs.size})"
        val recent = if (logs.size > 14) logs.takeLast(14) else logs
        val sig = "${logs.size}:${recent.lastOrNull()?.id ?: -1L}"
        if (sig == lastRenderedLogSignature) return
        lastRenderedLogSignature = sig

        container.removeAllViews()
        if (recent.isEmpty()) {
            val emptyTv = consoleEmptyView ?: TextView(context).apply {
                text = "No logs yet — tap START"
                setTextColor(Color.parseColor("#8F5C6A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = Typeface.MONOSPACE
                setPadding(0, dp(4), 0, dp(2))
            }.also { consoleEmptyView = it }
            container.addView(emptyTv)
            return
        }

        for (entry in recent) {
            val rowTv = TextView(context).apply {
                text = formatConsoleLine(entry)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f)
                typeface = Typeface.MONOSPACE
                setLineSpacing(0f, 1.08f)
                setPadding(dp(4), dp(2), dp(4), dp(2))
                background = GradientDrawable().apply {
                    cornerRadius = dp(5).toFloat()
                    setColor(Color.parseColor("#16070C"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = dp(3) }
            }
            container.addView(rowTv)
        }
        consoleScrollView?.post {
            consoleScrollView?.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun formatConsoleLine(entry: BotLogEntry): CharSequence {
        val sb = SpannableStringBuilder()
        val timeText = "${entry.time} "
        sb.append(timeText)
        sb.setSpan(
            ForegroundColorSpan(Color.parseColor("#8F5C6A")),
            0,
            timeText.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )

        val tagStart = sb.length
        val tagText = "[${entry.level.tag}] "
        sb.append(tagText)
        sb.setSpan(
            ForegroundColorSpan(Color.parseColor(logColorHex(entry.level))),
            tagStart,
            sb.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )

        val msgStart = sb.length
        sb.append(entry.message)
        sb.setSpan(
            ForegroundColorSpan(Color.parseColor("#F8E8EC")),
            msgStart,
            sb.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        return sb
    }

    private fun logColorHex(level: LogLevel): String = when (level) {
        LogLevel.GLORY -> "#FFB800"
        LogLevel.MATCH -> "#00FF94"
        LogLevel.SQUAD -> "#C084FC"
        LogLevel.SUCCESS -> "#00F0FF"
        LogLevel.WARNING -> "#FF9E3D"
        LogLevel.ERROR -> "#FF3D5E"
        LogLevel.INFO -> "#D6A8B2"
    }

    private data class VisualBadge(
        val text: String,
        val accentHex: String,
        val bgHex: String,
        val borderHex: String = accentHex,
    )

    private fun computeSquadVisual(snapshot: EngineSnapshot): VisualBadge {
        if (!snapshot.isRunning) {
            return VisualBadge("${snapshot.config.squadCount} SQ • STANDBY", "#D6A8B2", "#280B14")
        }
        val slots = if (snapshot.totalSquadSlots > 0) snapshot.totalSquadSlots else snapshot.config.botCount
        val inv = snapshot.totalInvitedBots
        val joined = snapshot.totalJoinedSquadBots
        if (joined >= slots && slots > 0) {
            return VisualBadge("FULL $joined/$slots • AUTO", "#00FF94", "#053622")
        }
        if (inv > 0 || joined > 0) {
            return VisualBadge("Inv $inv • Team $joined/$slots", "#FFB800", "#382704")
        }
        return VisualBadge("FORMING SQUAD...", "#00F0FF", "#062E3B")
    }

    private fun computeGuildJoinVisual(joinState: GuildJoinState): VisualBadge = when (joinState) {
        GuildJoinState.JOINED -> VisualBadge("JOINED GUILD", "#00FF94", "#053622")
        GuildJoinState.JOINING -> VisualBadge("JOINING GUILD...", "#FFB800", "#382704")
        GuildJoinState.FAILED -> VisualBadge("NOT JOINED", "#FF3D5E", "#3E0614")
        GuildJoinState.PENDING -> VisualBadge("WAIT TO JOIN", "#00F0FF", "#062E3B")
        GuildJoinState.NOT_SET -> VisualBadge("NO GUILD UID", "#FF3D5E", "#3E0614")
    }

    private fun computeLiveActivityVisual(snapshot: EngineSnapshot): VisualBadge {
        if (!snapshot.isRunning) {
            return VisualBadge("OFFLINE", "#FF3D5E", "#3E0614", "#FF173A")
        }
        val active = snapshot.bots.filter { !it.isPaused }
        val inMatchCount = active.count { it.status == BotRuntimeStatus.IN_MATCH }
        if (inMatchCount > 0 || snapshot.liveMatches > 0) {
            val count = maxOf(inMatchCount, snapshot.liveMatches)
            return VisualBadge("IN GAME ($count LIVE)", "#00FF94", "#053622")
        }
        if (active.any { it.status == BotRuntimeStatus.SEARCHING }) {
            return VisualBadge("MATCHING (BR)...", "#00F0FF", "#062E3B")
        }
        if (active.any { it.status == BotRuntimeStatus.IN_TEAM }) {
            return VisualBadge("IN SQUAD", "#FF3D5E", "#360815")
        }
        if (active.any { it.status == BotRuntimeStatus.ONLINE }) {
            return VisualBadge("FF LOBBY", "#00F0FF", "#062E3B")
        }
        if (active.any { it.status == BotRuntimeStatus.JOINING_CLAN }) {
            return VisualBadge("JOINING GUILD...", "#FFB800", "#382704")
        }
        if (snapshot.genProgress.active) {
            return VisualBadge("CREATING BOTS...", "#FFB800", "#382704")
        }
        return VisualBadge("LOGIN / AUTH...", "#FFB800", "#382704")
    }

    private fun formatCompactGlory(value: Long): String = when {
        value >= 100_000L && value % 100_000L == 0L -> "${value / 100_000L}L+"
        value >= 100_000L -> String.format(java.util.Locale.US, "%.1fL", value / 100_000.0)
        value >= 1_000L && value % 1_000L == 0L -> "${value / 1_000L}K"
        else -> value.toString()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).toInt()
    }
}
