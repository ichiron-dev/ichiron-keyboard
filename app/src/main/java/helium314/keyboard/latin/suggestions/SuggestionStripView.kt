///*
// * Copyright (C) 2011 The Android Open Source Project
// * modified
// * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
// */
//package helium314.keyboard.latin.suggestions
//
//import android.annotation.SuppressLint
//import android.content.BroadcastReceiver
//import android.content.Context
//import android.content.Intent
//import android.content.IntentFilter
//import android.content.SharedPreferences
//import android.content.SharedPreferences.OnSharedPreferenceChangeListener
//import android.graphics.Color
//import android.graphics.drawable.Drawable
//import android.graphics.drawable.GradientDrawable
//import android.text.TextUtils
//import android.util.AttributeSet
//import android.util.TypedValue
//import android.view.GestureDetector
//import android.view.GestureDetector.SimpleOnGestureListener
//import android.view.LayoutInflater
//import android.view.MotionEvent
//import android.view.View
//import android.view.View.OnLongClickListener
//import android.view.ViewGroup
//import android.view.accessibility.AccessibilityEvent
//import android.widget.ImageButton
//import android.widget.LinearLayout
//import android.widget.RelativeLayout
//import android.widget.TextView
//import androidx.core.view.isGone
//import androidx.core.view.isVisible
//import androidx.localbroadcastmanager.content.LocalBroadcastManager
//import helium314.keyboard.compat.isDeviceLocked
//import helium314.keyboard.event.HapticEvent
//import helium314.keyboard.keyboard.KeyboardSwitcher
//import helium314.keyboard.keyboard.internal.KeyboardIconsSet
//import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
//import helium314.keyboard.latin.AudioAndHapticFeedbackManager
//import helium314.keyboard.latin.R
//import helium314.keyboard.latin.SuggestedWords
//import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
//import helium314.keyboard.latin.common.ColorType
//import helium314.keyboard.latin.common.Colors
//import helium314.keyboard.latin.common.Constants
//import helium314.keyboard.latin.define.DebugFlags
//import helium314.keyboard.latin.settings.DebugSettings
//import helium314.keyboard.latin.settings.Defaults
//import helium314.keyboard.latin.settings.Settings
//import helium314.keyboard.latin.utils.Log
//import helium314.keyboard.latin.utils.ToolbarKey
//import helium314.keyboard.latin.utils.ToolbarMode
//import helium314.keyboard.latin.utils.addPinnedKey
//import helium314.keyboard.latin.utils.createToolbarKey
//import helium314.keyboard.latin.utils.dpToPx
//import helium314.keyboard.latin.utils.getCodeForToolbarKey
//import helium314.keyboard.latin.utils.getCodeForToolbarKeyLongClick
//import helium314.keyboard.latin.utils.getEnabledToolbarKeys
//import helium314.keyboard.latin.utils.getPinnedToolbarKeys
//import helium314.keyboard.latin.utils.prefs
//import helium314.keyboard.latin.utils.removeFirst
//import helium314.keyboard.latin.utils.removePinnedKey
//import helium314.keyboard.latin.utils.setToolbarButtonsActivatedStateOnPrefChange
//import java.util.concurrent.atomic.AtomicBoolean
//import kotlin.math.min
//
//
//@SuppressLint("InflateParams")
//class SuggestionStripView(context: Context, attrs: AttributeSet?, defStyle: Int) :
//    RelativeLayout(context, attrs, defStyle), View.OnClickListener, OnLongClickListener, OnSharedPreferenceChangeListener {
//
//    /** Construct a [SuggestionStripView] for showing suggestions to be picked by the user. */
//    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, R.attr.suggestionStripViewStyle)
//
//    interface Listener {
//        fun pickSuggestionManually(word: SuggestedWordInfo?)
//        fun onCodeInput(primaryCode: Int, x: Int, y: Int, isKeyRepeat: Boolean)
//        fun removeSuggestion(word: String?)
//        fun removeExternalSuggestions()
//    }
//
//    private val moreSuggestionsContainer: View
//    private val wordViews = ArrayList<TextView>()
//    private val debugInfoViews = ArrayList<TextView>()
//    private val dividerViews = ArrayList<View>()
//
//    init {
//        val inflater = LayoutInflater.from(context)
//        inflater.inflate(R.layout.suggestions_strip, this)
//        moreSuggestionsContainer = inflater.inflate(R.layout.more_suggestions, null)
//
//        val colors = Settings.getValues().mColors
//        colors.setBackground(this, ColorType.STRIP_BACKGROUND)
//        val customTypeface = Settings.getInstance().customTypeface
//        repeat(SuggestedWords.MAX_SUGGESTIONS) {
//            val word = TextView(context, null, R.attr.suggestionWordStyle)
//            word.contentDescription = resources.getString(R.string.spoken_empty_suggestion)
//            word.setOnClickListener(this)
//            word.setOnLongClickListener(this)
//            if (customTypeface != null)
//                word.typeface = customTypeface
//            colors.setBackground(word, ColorType.STRIP_BACKGROUND)
//            wordViews.add(word)
//            val divider = inflater.inflate(R.layout.suggestion_divider, null)
//            dividerViews.add(divider)
//            val info = TextView(context, null, R.attr.suggestionWordStyle)
//            info.setTextColor(colors.get(ColorType.KEY_TEXT))
//            info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, DEBUG_INFO_TEXT_SIZE_IN_DIP)
//            debugInfoViews.add(info)
//        }
//
//        DEBUG_SUGGESTIONS = context.prefs().getBoolean(DebugSettings.PREF_SHOW_SUGGESTION_INFOS, Defaults.PREF_SHOW_SUGGESTION_INFOS)
//    }
//
//    // toolbar views, drawables and setup
//    private val toolbar: ViewGroup = findViewById(R.id.toolbar)
//    private val toolbarContainer: View = findViewById(R.id.toolbar_container)
//    private val pinnedKeys: ViewGroup = findViewById(R.id.pinned_keys)
//    private val suggestionsStrip: ViewGroup = findViewById(R.id.suggestions_strip)
//    private val toolbarExpandKey = findViewById<ImageButton>(R.id.suggestions_strip_toolbar_key)
//    private val incognitoIcon = KeyboardIconsSet.instance.getNewDrawable(ToolbarKey.INCOGNITO.name, context)
//    private val toolbarArrowIcon = KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_TOOLBAR_KEY, context)
//    private val defaultToolbarBackground: Drawable = toolbarExpandKey.background
//    private val enabledToolKeyBackground = GradientDrawable()
//    private var direction = 1 // 1 if LTR, -1 if RTL
//
//    private val toolbarKeyLayoutParams = LinearLayout.LayoutParams(
//        resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_edge_key_width),
//        LinearLayout.LayoutParams.MATCH_PARENT
//    )
//
//    init {
//        val colors = Settings.getValues().mColors
//
//        // expand key
//        val toolbarHeight = min(toolbarExpandKey.layoutParams.height, resources.getDimension(R.dimen.config_suggestions_strip_height).toInt())
//        toolbarExpandKey.layoutParams.height = toolbarHeight
//        toolbarExpandKey.layoutParams.width = toolbarHeight
//        colors.setBackground(toolbarExpandKey, ColorType.STRIP_BACKGROUND)
//        colors.setColor(toolbarExpandKey, ColorType.TOOL_BAR_EXPAND_KEY)
//        colors.setColor(toolbarExpandKey.background, ColorType.TOOL_BAR_EXPAND_KEY_BACKGROUND)
//
//        // background indicator for pinned keys
//        val color = colors.get(ColorType.TOOL_BAR_KEY_ENABLED_BACKGROUND) or -0x1000000
//        enabledToolKeyBackground.colors = intArrayOf(color, Color.TRANSPARENT)
//        enabledToolKeyBackground.gradientType = GradientDrawable.RADIAL_GRADIENT
//        enabledToolKeyBackground.gradientRadius = resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_height) / 2.1f
//
//        val mToolbarMode = if (isGone) ToolbarMode.HIDDEN else Settings.getValues().mToolbarMode
//        if (mToolbarMode == ToolbarMode.TOOLBAR_KEYS) {
//            setToolbarVisibility(true)
//        }
//
//        // toolbar keys setup
//        if (mToolbarMode == ToolbarMode.TOOLBAR_KEYS || mToolbarMode == ToolbarMode.EXPANDABLE) {
//            for (key in getEnabledToolbarKeys(context.prefs())) {
//                val button = createToolbarKey(context, key)
//                button.layoutParams = toolbarKeyLayoutParams
//                setupKey(button, colors)
//                toolbar.addView(button)
//            }
//        }
//        if (!isGone && !Settings.getValues().mSuggestionStripHiddenPerUserSettings) {
//            for (pinnedKey in getPinnedToolbarKeys(context.prefs())) {
//                val button = createToolbarKey(context, pinnedKey)
//                button.layoutParams = toolbarKeyLayoutParams
//                setupKey(button, colors)
//                pinnedKeys.addView(button)
//                val pinnedKeyInToolbar = toolbar.findViewWithTag<View>(pinnedKey)
//                if (pinnedKeyInToolbar != null && Settings.getValues().mQuickPinToolbarKeys)
//                    pinnedKeyInToolbar.background = enabledToolKeyBackground
//            }
//        }
//
//        updateKeys()
//    }
//
//    private lateinit var listener: Listener
//    private var suggestedWords = SuggestedWords.getEmptyInstance()
//    private var startIndexOfMoreSuggestions = 0
//    private var isExternalSuggestionVisible = false
//    private val layoutHelper = SuggestionStripLayoutHelper(context, attrs, defStyle, wordViews, dividerViews, debugInfoViews)
//    private val moreSuggestionsView = moreSuggestionsContainer.findViewById<MoreSuggestionsView>(R.id.more_suggestions_view).apply {
//        val slidingListener = object : SimpleOnGestureListener() {
//            override fun onScroll(down: MotionEvent?, me: MotionEvent, deltaX: Float, deltaY: Float): Boolean {
//                if (down == null) return false
//                val dy = me.y - down.y
//                return if (toolbarContainer.visibility != VISIBLE && deltaY > 0 && dy < (-10).dpToPx(resources)) showMoreSuggestions()
//                else false
//            }
//        }
//        gestureDetector = GestureDetector(context, slidingListener)
//    }
//
//    // -------------------------------------------------------------------------
//    // BroadcastReceiver: รับค่าจาก BarcodeScannerActivity แล้วส่งเข้า input
//    // -------------------------------------------------------------------------
////    private val barcodeReceiver = object : BroadcastReceiver() {
////        override fun onReceive(context: Context, intent: Intent) {
////            val value = intent.getStringExtra("value") ?: return
////            android.util.Log.d("IchironScan", "Received barcode result: $value")
////            postDelayed({
////                sendTextToInput(value)
////            }, 500L)
////        }
////    }
//
//    private val barcodeReceiver = object : BroadcastReceiver() {
//        override fun onReceive(context: Context, intent: Intent) {
//            val rawValue = intent.getStringExtra("value") ?: return
//            val packageName = intent.getStringExtra("package") ?: "default"
//
//            // 1. ประมวลผลข้อความตาม Rule (เติม ${ENTER} ถ้าตั้งค่าไว้)
//            val formattedValue = ScannerRuleUtils.getFormattedOutput(rawValue, packageName, context)
//
//            android.util.Log.d("IchironScan", "Formatting for $packageName: $formattedValue")
//
//            postDelayed({
//                // 2. ส่งข้อความเข้า Input Field
//                sendTextToInput(formattedValue)
//
//                // 3. ตรวจสอบว่าต้องส่ง Enter หรือไม่
//                if (formattedValue.endsWith("\n")) {
//                    // ส่งรหัส Enter (Key Code 66) เหมือนการกดคีย์บอร์ดจริงๆ
//                    listener.onCodeInput(KeyCode.ENTER, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, false)
//                }
//            }, 500L)
//        }
//    }
//
//
//    // public stuff
//
//    val isShowingMoreSuggestionPanel get() = moreSuggestionsView.isShowingInParent
//
//    /** A connection back to the input method. */
//    fun setListener(newListener: Listener, inputView: View) {
//        listener = newListener
//        moreSuggestionsView.listener = newListener
//        moreSuggestionsView.mainKeyboardView = inputView.findViewById(R.id.keyboard_view)
//    }
//
//    fun setRtl(isRtlLanguage: Boolean) {
//        val newLayoutDirection: Int
//        if (!Settings.getValues().mVarToolbarDirection)
//            newLayoutDirection = LAYOUT_DIRECTION_LOCALE
//        else {
//            newLayoutDirection = if (isRtlLanguage) LAYOUT_DIRECTION_RTL else LAYOUT_DIRECTION_LTR
//            direction = if (isRtlLanguage) -1 else 1
//            toolbarExpandKey.scaleX = (if (toolbarContainer.visibility != VISIBLE) 1f else -1f) * direction
//        }
//        layoutDirection = newLayoutDirection
//        suggestionsStrip.layoutDirection = newLayoutDirection
//    }
//
//    fun setToolbarVisibility(toolbarVisible: Boolean) {
//        val locked = isDeviceLocked(context)
//        pinnedKeys.isVisible = !locked && !toolbarVisible
//        suggestionsStrip.isVisible = locked || !toolbarVisible
//        toolbarContainer.isVisible = !locked && toolbarVisible
//
//        if (DEBUG_SUGGESTIONS) {
//            for (view in debugInfoViews) {
//                view.visibility = suggestionsStrip.visibility
//            }
//        }
//
//        toolbarExpandKey.scaleX = (if (toolbarVisible && !locked) -1f else 1f) * direction
//    }
//
//    fun setSuggestions(suggestions: SuggestedWords, isRtlLanguage: Boolean) {
//        clear()
//        setRtl(isRtlLanguage)
//        suggestedWords = suggestions
//        startIndexOfMoreSuggestions = layoutHelper.layoutAndReturnStartIndexOfMoreSuggestions(
//            context, suggestedWords, suggestionsStrip, this
//        )
//        isExternalSuggestionVisible = false
//        updateKeys()
//    }
//
//    fun setExternalSuggestionView(view: View?, addCloseButton: Boolean) {
//        clear()
//        isExternalSuggestionVisible = true
//
//        if (addCloseButton) {
//            val wrapper = LinearLayout(context)
//            wrapper.layoutParams = LinearLayout.LayoutParams(suggestionsStrip.width - 30.dpToPx(resources), LayoutParams.MATCH_PARENT)
//            wrapper.addView(view)
//            suggestionsStrip.addView(wrapper)
//
//            val closeButton = createToolbarKey(context, ToolbarKey.CLOSE_HISTORY)
//            closeButton.layoutParams = toolbarKeyLayoutParams
//            setupKey(closeButton, Settings.getValues().mColors)
//            closeButton.setOnClickListener {
//                listener.removeExternalSuggestions()
//            }
//            suggestionsStrip.addView(closeButton)
//        } else {
//            suggestionsStrip.addView(view)
//        }
//
//        if (Settings.getValues().mAutoHideToolbar) setToolbarVisibility(false)
//    }
//
//    fun setMoreSuggestionsHeight(remainingHeight: Int) {
//        layoutHelper.setMoreSuggestionsHeight(remainingHeight)
//    }
//
//    fun dismissMoreSuggestionsPanel() {
//        moreSuggestionsView.dismissPopupKeysPanel()
//    }
//
//    // overrides: necessarily public, but not used from outside
//
//    override fun onAttachedToWindow() {
//        super.onAttachedToWindow()
//        // ✅ Register receiver เพื่อรับค่าจาก BarcodeScannerActivity
//        val filter = IntentFilter("helium314.keyboard.BARCODE_RESULT")
//        LocalBroadcastManager.getInstance(context).registerReceiver(barcodeReceiver, filter)
//    }
//
//    override fun onDetachedFromWindow() {
//        super.onDetachedFromWindow()
//        // ✅ Unregister receiver เพื่อป้องกัน memory leak
//        LocalBroadcastManager.getInstance(context).unregisterReceiver(barcodeReceiver)
//        dismissMoreSuggestionsPanel()
//    }
//
//    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
//        setToolbarButtonsActivatedStateOnPrefChange(pinnedKeys, key)
//        setToolbarButtonsActivatedStateOnPrefChange(toolbar, key)
//    }
//
//    override fun onVisibilityChanged(view: View, visibility: Int) {
//        super.onVisibilityChanged(view, visibility)
//        // workaround for a bug with inline suggestions views that just keep showing up otherwise
//        if (view === this)
//            suggestionsStrip.visibility = visibility
//    }
//
//    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
//        // Called by the framework when the size is known.
//    }
//
//    override fun dispatchPopulateAccessibilityEvent(event: AccessibilityEvent): Boolean {
//        // Don't populate accessibility event with suggested words and voice key.
//        return true
//    }
//
//    override fun onInterceptTouchEvent(motionEvent: MotionEvent): Boolean {
//        if (isExternalSuggestionVisible) {
//            return false
//        }
//        return moreSuggestionsView.shouldInterceptTouchEvent(motionEvent)
//    }
//
//    @SuppressLint("ClickableViewAccessibility")
//    override fun onTouchEvent(motionEvent: MotionEvent): Boolean {
//        moreSuggestionsView.touchEvent(motionEvent)
//        return true
//    }
//
//    override fun onClick(view: View) {
//        AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, this, HapticEvent.KEY_PRESS)
//        val tag = view.tag
//
//        if (tag is ToolbarKey) {
//            // ✅ ตรวจ BARCODE_SCAN ก่อน เพราะ getCodeForToolbarKey จะคืน UNSPECIFIED
//            if (tag == ToolbarKey.BARCODE_SCAN) {
//                launchScanner()
//                return
//            }
//            val code = getCodeForToolbarKey(tag)
//            if (code != KeyCode.UNSPECIFIED) {
//                Log.d(TAG, "click toolbar key $tag")
//                listener.onCodeInput(code, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, false)
//                if (tag === ToolbarKey.INCOGNITO) updateKeys()
//                return
//            }
//        }
//        if (view === toolbarExpandKey) {
//            setToolbarVisibility(toolbarContainer.visibility != VISIBLE)
//        }
//
//        // tag for word views is set in SuggestionStripLayoutHelper
//        if (tag is Int) {
//            if (tag >= suggestedWords.size()) {
//                return
//            }
//            val wordInfo = suggestedWords.getInfo(tag)
//            listener.pickSuggestionManually(wordInfo)
//        }
//    }
//
//    override fun onLongClick(view: View): Boolean {
//        AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(this, HapticEvent.KEY_LONG_PRESS)
//        if (view.tag is ToolbarKey) {
//            onLongClickToolbarKey(view)
//            return true
//        }
//        return if (view is TextView && wordViews.contains(view)) {
//            onLongClickSuggestion(view)
//        } else {
//            showMoreSuggestions()
//        }
//    }
//
//    // -------------------------------------------------------------------------
//    // Scanner: เปิด BarcodeScannerActivity
//    // -------------------------------------------------------------------------
//    private fun launchScanner() {
//        android.util.Log.d("IchironScan", "Button Pressed - Launching Scanner!")
//        val intent = Intent(context, BarcodeScannerActivity::class.java)
//        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
//        context.startActivity(intent)
//    }
//
//    // -------------------------------------------------------------------------
//    // ส่งข้อความเข้า input field ทีละตัวอักษร
//    // -------------------------------------------------------------------------
//    private fun sendTextToInput(text: String) {
//        if (text.isEmpty()) return
//        try {
//            // ✅ ใช้ pickSuggestionManually กับ SuggestedWordInfo แบบ TYPED
//            // เพื่อให้ส่งข้อความตรงไปยัง InputConnection โดยไม่ผ่าน autocorrect
//            val wordInfo = SuggestedWordInfo(
//                text,
//                "" ,
//                SuggestedWordInfo.MAX_SCORE,
//                SuggestedWordInfo.KIND_TYPED,
//                null,
//                SuggestedWordInfo.NOT_AN_INDEX,
//                SuggestedWordInfo.NOT_A_CONFIDENCE
//            )
//            listener.pickSuggestionManually(wordInfo)
//            android.util.Log.d("IchironScan", "Text sent successfully: $text")
//        } catch (e: Exception) {
//            android.util.Log.e("IchironScan", "Error sending text: ${e.message}")
//            // fallback: ส่งทีละตัว
//            for (char in text) {
//                listener.onCodeInput(
//                    char.code,
//                    Constants.SUGGESTION_STRIP_COORDINATE,
//                    Constants.SUGGESTION_STRIP_COORDINATE,
//                    false
//                )
//            }
//        }
//    }
//
//    // actually private stuff
//
//    private fun onLongClickToolbarKey(view: View) {
//        val tag = view.tag as? ToolbarKey ?: return
//        if (!Settings.getValues().mQuickPinToolbarKeys || view.parent === pinnedKeys) {
//            val longClickCode = getCodeForToolbarKeyLongClick(tag)
//            if (longClickCode != KeyCode.UNSPECIFIED) {
//                listener.onCodeInput(longClickCode, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, false)
//            }
//        } else if (view.parent === toolbar) {
//            val pinnedKeyView = pinnedKeys.findViewWithTag<View>(tag)
//            if (pinnedKeyView == null) {
//                addKeyToPinnedKeys(tag)
//                toolbar.findViewWithTag<View>(tag).background = enabledToolKeyBackground
//                addPinnedKey(context.prefs(), tag)
//            } else {
//                removePinnedKey(context.prefs(), tag)
//                toolbar.findViewWithTag<View>(tag).background = defaultToolbarBackground.constantState?.newDrawable(resources)
//                pinnedKeys.removeView(pinnedKeyView)
//            }
//        }
//    }
//
//    @SuppressLint("ClickableViewAccessibility")
//    private fun onLongClickSuggestion(wordView: TextView): Boolean {
//        var showIcon = true
//        if (wordView.tag is Int) {
//            val index = wordView.tag as Int
//            if (index < suggestedWords.size() && suggestedWords.getInfo(index).mSourceDict == helium314.keyboard.latin.dictionary.Dictionary.DICTIONARY_USER_TYPED)
//                showIcon = false
//        }
//        if (showIcon) {
//            val icon = KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_BIN, context)!!
//            Settings.getValues().mColors.setColor(icon, ColorType.REMOVE_SUGGESTION_ICON)
//            val w = icon.intrinsicWidth
//            val h = icon.intrinsicHeight
//            wordView.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null)
//            wordView.ellipsize = TextUtils.TruncateAt.END
//            val downOk = AtomicBoolean(false)
//            wordView.setOnTouchListener { _, motionEvent ->
//                if (motionEvent.action == MotionEvent.ACTION_UP && downOk.get()) {
//                    val x = motionEvent.x
//                    val y = motionEvent.y
//                    if (0 < x && x < w && 0 < y && y < h) {
//                        removeSuggestion(wordView)
//                        wordView.cancelLongPress()
//                        wordView.isPressed = false
//                        return@setOnTouchListener true
//                    }
//                } else if (motionEvent.action == MotionEvent.ACTION_DOWN) {
//                    val x = motionEvent.x
//                    val y = motionEvent.y
//                    if (0 < x && x < w && 0 < y && y < h) {
//                        downOk.set(true)
//                    }
//                }
//                false
//            }
//        }
//        if (DebugFlags.DEBUG_ENABLED && (isShowingMoreSuggestionPanel || !showMoreSuggestions())) {
//            showSourceDict(wordView)
//            return true
//        }
//        return showMoreSuggestions()
//    }
//
//    private fun showMoreSuggestions(): Boolean {
//        if (suggestedWords.size() <= startIndexOfMoreSuggestions) {
//            return false
//        }
//        if (!moreSuggestionsView.show(
//                suggestedWords, startIndexOfMoreSuggestions, moreSuggestionsContainer, layoutHelper, this
//            ))
//            return false
//        for (i in 0..<startIndexOfMoreSuggestions) {
//            wordViews[i].isPressed = false
//        }
//        return true
//    }
//
//    private fun showSourceDict(wordView: TextView) {
//        val word = wordView.text.toString()
//        val index = wordView.tag as? Int ?: return
//        if (index >= suggestedWords.size()) return
//        val info = suggestedWords.getInfo(index)
//        if (info.word != word) return
//
//        val text = info.mSourceDict.mDictType + ":" + info.mSourceDict.mLocale
//        if (isShowingMoreSuggestionPanel) {
//            moreSuggestionsView.dismissPopupKeysPanel()
//        }
//        KeyboardSwitcher.getInstance().showToast(text, true)
//    }
//
//    private fun removeSuggestion(wordView: TextView) {
//        val word = wordView.text.toString()
//        listener.removeSuggestion(word)
//        moreSuggestionsView.dismissPopupKeysPanel()
//        val suggestedWordInfos = ArrayList<SuggestedWordInfo>()
//        for (i in 0..<suggestedWords.size()) {
//            val info = suggestedWords.getInfo(i)
//            if (info.word != word) suggestedWordInfos.add(info)
//        }
//        suggestedWords.mRawSuggestions?.removeFirst { it.word == word }
//
//        val newSuggestedWords = SuggestedWords(
//            suggestedWordInfos, suggestedWords.mRawSuggestions, suggestedWords.typedWordInfo, suggestedWords.mTypedWordValid,
//            suggestedWords.mWillAutoCorrect, suggestedWords.mIsObsoleteSuggestions, suggestedWords.mInputStyle, suggestedWords.mSequenceNumber
//        )
//        setSuggestions(newSuggestedWords, direction != 1)
//        suggestionsStrip.isVisible = true
//
//        if (this.suggestedWords.isEmpty && Settings.getValues().mAutoShowToolbar) {
//            setToolbarVisibility(true)
//        }
//    }
//
//    private fun clear() {
//        suggestionsStrip.removeAllViews()
//        if (DEBUG_SUGGESTIONS) removeAllDebugInfoViews()
//        if (!toolbarContainer.isVisible)
//            suggestionsStrip.isVisible = true
//        dismissMoreSuggestionsPanel()
//        for (word in wordViews) {
//            word.setOnTouchListener(null)
//        }
//    }
//
//    private fun removeAllDebugInfoViews() {
//        for (debugInfoView in debugInfoViews) {
//            val parent = debugInfoView.parent
//            if (parent is ViewGroup) {
//                parent.removeView(debugInfoView)
//            }
//        }
//    }
//
//    fun updateVoiceKey() {
//        val show = Settings.getValues().mShowsVoiceInputKey
//        toolbar.findViewWithTag<View>(ToolbarKey.VOICE)?.isVisible = show
//        pinnedKeys.findViewWithTag<View>(ToolbarKey.VOICE)?.isVisible = show
//    }
//
//    private fun updateKeys() {
//        updateVoiceKey()
//        val settingsValues = Settings.getValues()
//
//        val toolbarIsExpandable = settingsValues.mToolbarMode == ToolbarMode.EXPANDABLE
//        if (settingsValues.mIncognitoModeEnabled) {
//            toolbarExpandKey.setImageDrawable(incognitoIcon)
//            toolbarExpandKey.isVisible = true
//        } else {
//            toolbarExpandKey.setImageDrawable(toolbarArrowIcon)
//            toolbarExpandKey.isVisible = toolbarIsExpandable
//        }
//
//        val hideToolbarKeys = isDeviceLocked(context)
//        toolbarExpandKey.setOnClickListener(if (hideToolbarKeys || !toolbarIsExpandable) null else this)
//        pinnedKeys.visibility = if (hideToolbarKeys) GONE else suggestionsStrip.visibility
//        isExternalSuggestionVisible = false
//    }
//
//    private fun addKeyToPinnedKeys(pinnedKey: ToolbarKey) {
//        val original = toolbar.findViewWithTag<ImageButton>(pinnedKey) ?: return
//        val copy = ImageButton(context, null, R.attr.suggestionWordStyle)
//        copy.tag = pinnedKey
//        copy.scaleType = original.scaleType
//        copy.scaleX = original.scaleX
//        copy.scaleY = original.scaleY
//        copy.contentDescription = original.contentDescription
//        copy.setImageDrawable(original.drawable)
//        copy.layoutParams = original.layoutParams
//        copy.isActivated = original.isActivated
//        setupKey(copy, Settings.getValues().mColors)
//        pinnedKeys.addView(copy)
//    }
//
//    private fun setupKey(view: ImageButton, colors: Colors) {
//        view.setOnClickListener(this)
//        view.setOnLongClickListener(this)
//        colors.setColor(view, ColorType.TOOL_BAR_KEY)
//        colors.setBackground(view, ColorType.STRIP_BACKGROUND)
//    }
//
//    companion object {
//        @JvmField
//        var DEBUG_SUGGESTIONS = false
//        private const val DEBUG_INFO_TEXT_SIZE_IN_DIP = 6.5f
//        private val TAG = SuggestionStripView::class.java.simpleName
//    }
//}


// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.suggestions

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.SharedPreferences.OnSharedPreferenceChangeListener
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.View.OnLongClickListener
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.core.view.isGone
import androidx.core.view.isVisible
import helium314.keyboard.compat.isDeviceLocked
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.define.DebugFlags
import helium314.keyboard.latin.settings.DebugSettings
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.ToolbarMode
import helium314.keyboard.latin.utils.addPinnedKey
import helium314.keyboard.latin.utils.createToolbarKey
import helium314.keyboard.latin.utils.dpToPx
import helium314.keyboard.latin.utils.getCodeForToolbarKey
import helium314.keyboard.latin.utils.getCodeForToolbarKeyLongClick
import helium314.keyboard.latin.utils.getEnabledToolbarKeys
import helium314.keyboard.latin.utils.getPinnedToolbarKeys
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.removeFirst
import helium314.keyboard.latin.utils.removePinnedKey
import helium314.keyboard.latin.utils.setToolbarButtonsActivatedStateOnPrefChange
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min


@SuppressLint("InflateParams")
class SuggestionStripView(context: Context, attrs: AttributeSet?, defStyle: Int) :
    RelativeLayout(context, attrs, defStyle), View.OnClickListener, OnLongClickListener, OnSharedPreferenceChangeListener {

    /** Construct a [SuggestionStripView] for showing suggestions to be picked by the user. */
    constructor(context: Context, attrs: AttributeSet?) : this(context, attrs, R.attr.suggestionStripViewStyle)

    interface Listener {
        fun pickSuggestionManually(word: SuggestedWordInfo?)
        fun onCodeInput(primaryCode: Int, x: Int, y: Int, isKeyRepeat: Boolean)
        fun removeSuggestion(word: String?)
        fun removeExternalSuggestions()
    }

    private val moreSuggestionsContainer: View
    private val wordViews = ArrayList<TextView>()
    private val debugInfoViews = ArrayList<TextView>()
    private val dividerViews = ArrayList<View>()

    init {
        val inflater = LayoutInflater.from(context)
        inflater.inflate(R.layout.suggestions_strip, this)
        moreSuggestionsContainer = inflater.inflate(R.layout.more_suggestions, null)

        val colors = Settings.getValues().mColors
        colors.setBackground(this, ColorType.STRIP_BACKGROUND)
        val customTypeface = Settings.getInstance().customTypeface
        repeat(SuggestedWords.MAX_SUGGESTIONS) {
            val word = TextView(context, null, R.attr.suggestionWordStyle)
            word.contentDescription = resources.getString(R.string.spoken_empty_suggestion)
            word.setOnClickListener(this)
            word.setOnLongClickListener(this)
            if (customTypeface != null)
                word.typeface = customTypeface
            colors.setBackground(word, ColorType.STRIP_BACKGROUND)
            wordViews.add(word)
            val divider = inflater.inflate(R.layout.suggestion_divider, null)
            dividerViews.add(divider)
            val info = TextView(context, null, R.attr.suggestionWordStyle)
            info.setTextColor(colors.get(ColorType.KEY_TEXT))
            info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, DEBUG_INFO_TEXT_SIZE_IN_DIP)
            debugInfoViews.add(info)
        }

        DEBUG_SUGGESTIONS = context.prefs().getBoolean(DebugSettings.PREF_SHOW_SUGGESTION_INFOS, Defaults.PREF_SHOW_SUGGESTION_INFOS)
    }

    // toolbar views, drawables and setup
    private val toolbar: ViewGroup = findViewById(R.id.toolbar)
    private val toolbarContainer: View = findViewById(R.id.toolbar_container)
    private val pinnedKeys: ViewGroup = findViewById(R.id.pinned_keys)
    private val suggestionsStrip: ViewGroup = findViewById(R.id.suggestions_strip)
    private val toolbarExpandKey = findViewById<ImageButton>(R.id.suggestions_strip_toolbar_key)
    private val incognitoIcon = KeyboardIconsSet.instance.getNewDrawable(ToolbarKey.INCOGNITO.name, context)
    private val toolbarArrowIcon = KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_TOOLBAR_KEY, context)
    private val defaultToolbarBackground: Drawable = toolbarExpandKey.background
    private val enabledToolKeyBackground = GradientDrawable()
    private var direction = 1 // 1 if LTR, -1 if RTL

    private val toolbarKeyLayoutParams = LinearLayout.LayoutParams(
        resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_edge_key_width),
        LinearLayout.LayoutParams.MATCH_PARENT
    )

    init {
        val colors = Settings.getValues().mColors

        // expand key
        val toolbarHeight = min(toolbarExpandKey.layoutParams.height, resources.getDimension(R.dimen.config_suggestions_strip_height).toInt())
        toolbarExpandKey.layoutParams.height = toolbarHeight
        toolbarExpandKey.layoutParams.width = toolbarHeight
        colors.setBackground(toolbarExpandKey, ColorType.STRIP_BACKGROUND)
        colors.setColor(toolbarExpandKey, ColorType.TOOL_BAR_EXPAND_KEY)
        colors.setColor(toolbarExpandKey.background, ColorType.TOOL_BAR_EXPAND_KEY_BACKGROUND)

        // background indicator for pinned keys
        val color = colors.get(ColorType.TOOL_BAR_KEY_ENABLED_BACKGROUND) or -0x1000000
        enabledToolKeyBackground.colors = intArrayOf(color, Color.TRANSPARENT)
        enabledToolKeyBackground.gradientType = GradientDrawable.RADIAL_GRADIENT
        enabledToolKeyBackground.gradientRadius = resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_height) / 2.1f

        val mToolbarMode = if (isGone) ToolbarMode.HIDDEN else Settings.getValues().mToolbarMode
        if (mToolbarMode == ToolbarMode.TOOLBAR_KEYS) {
            setToolbarVisibility(true)
        }

        // toolbar keys setup
        if (mToolbarMode == ToolbarMode.TOOLBAR_KEYS || mToolbarMode == ToolbarMode.EXPANDABLE) {
            for (key in getEnabledToolbarKeys(context.prefs())) {
                val button = createToolbarKey(context, key)
                button.layoutParams = toolbarKeyLayoutParams
                setupKey(button, colors)
                toolbar.addView(button)
            }
        }

        if (!isGone && !Settings.getValues().mSuggestionStripHiddenPerUserSettings) {
            for (pinnedKey in getPinnedToolbarKeys(context.prefs())) {
                val button = createToolbarKey(context, pinnedKey)
                button.layoutParams = toolbarKeyLayoutParams
                setupKey(button, colors)
                pinnedKeys.addView(button)
                val pinnedKeyInToolbar = toolbar.findViewWithTag<View>(pinnedKey)
                if (pinnedKeyInToolbar != null && Settings.getValues().mQuickPinToolbarKeys)
                    pinnedKeyInToolbar.background = enabledToolKeyBackground
            }
        }

        updateKeys()
    }

    private lateinit var listener: Listener
    private var suggestedWords = SuggestedWords.getEmptyInstance()
    private var startIndexOfMoreSuggestions = 0
    private var isExternalSuggestionVisible = false
    private val layoutHelper = SuggestionStripLayoutHelper(context, attrs, defStyle, wordViews, dividerViews, debugInfoViews)
    private val moreSuggestionsView = moreSuggestionsContainer.findViewById<MoreSuggestionsView>(R.id.more_suggestions_view).apply {
        val slidingListener = object : SimpleOnGestureListener() {
            override fun onScroll(down: MotionEvent?, me: MotionEvent, deltaX: Float, deltaY: Float): Boolean {
                if (down == null) return false
                val dy = me.y - down.y
                return if (toolbarContainer.visibility != VISIBLE && deltaY > 0 && dy < (-10).dpToPx(resources)) showMoreSuggestions()
                else false
            }
        }
        gestureDetector = GestureDetector(context, slidingListener)
    }

    // -------------------------------------------------------------------------
    // BroadcastReceiver: รับค่าจาก BarcodeScannerActivity แล้วส่งเข้า input
    // -------------------------------------------------------------------------
//    private val barcodeReceiver = object : BroadcastReceiver() {
//        override fun onReceive(context: Context, intent: Intent) {
//            val rawValue = intent.getStringExtra("value") ?: return
//
//            // ✅ ดึงชื่อแอปปัจจุบันผ่าน Settings (วิธีที่เสถียรที่สุดใน Ichiron)
//            val currentPackage = Settings.getValues()?.mInputAttributes?.mTargetApplicationPackageName ?: "default"
//
//            // 1. ประมวลผลข้อความตาม Rule (จะแทนที่ ${ENTER} เป็น \n ให้อัตโนมัติ)
//            val formattedValue = ScannerOutputManager.getFormattedOutput(rawValue, currentPackage, context)
//
//            android.util.Log.d("IchironScan", "App: $currentPackage, Result: $formattedValue")
//
////            postDelayed({
////                // 2. ตรวจสอบว่าผลลัพธ์มีคำสั่ง Enter (\n) หรือไม่
////                val needsEnter = formattedValue.contains("\n")
////                // ลบ \n ออกเพื่อให้เหลือแต่ข้อความที่จะพิมพ์ลงช่องข้อความจริงๆ
////                val cleanValue = formattedValue.replace("\n", "")
////
////                // 3. ส่งข้อความที่สแกนได้เข้าช่องพิมพ์
////                sendTextToInput(cleanValue)
////
////                // 4. ถ้ากฎระบุว่าต้องมี Enter ให้จำลองการกดปุ่ม Enter บนคีย์บอร์ดจริง
////                if (needsEnter) {
////                    // ✅ ใช้ Constants.CODE_ENTER ตามมาตรฐานของโปรเจกต์
//////                    listener.onCodeInput(
//////                        Constants.CODE_ENTER,
//////                        Constants.SUGGESTION_STRIP_COORDINATE,
//////                        Constants.SUGGESTION_STRIP_COORDINATE,
//////                        false
//////                    )
////
////                    listener.onCodeInput(
////                        KeyCode.ENTER, // ใน Floris KeyCode คือ Enum ที่รวมรหัสพิเศษไว้
////                        Constants.SUGGESTION_STRIP_COORDINATE,
////                        Constants.SUGGESTION_STRIP_COORDINATE,
////                        false
////                    )
////                }
////            }, 500L)
//
////            postDelayed({
////                val needsSearch = formattedValue.contains("\u0001")
////                val needsEnter = formattedValue.contains("\n")
////                val cleanValue = formattedValue.replace("\u0001", "").replace("\n", "")
////
////                sendTextToInput(cleanValue)
////
////                if (needsSearch) {
////                    // ✅ ส่งสัญญาณ Search/Submit (รหัส -10006 หรือรหัสที่สัมพันธ์กับ Search)
////                    listener.onCodeInput(KeyCode.ACTION_NEXT, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, false)
////                } else if (needsEnter) {
////                    listener.onCodeInput(Constants.CODE_ENTER, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, false)
////                }
////            }, 500L)
//
//            postDelayed({
//                // 2. ตรวจสอบว่าในกฎระบุว่าต้องส่ง Action (Submit/Enter) หรือไม่
//                val needsSubmit = formattedValue.contains("\n")
//                // ลบสัญลักษณ์ควบคุมออกก่อนส่งเข้าช่องพิมพ์
//                val cleanValue = formattedValue.replace("\n", "").replace("\u0001", "")
//
//                // 3. ส่งข้อความสแกนเข้าช่องพิมพ์
//                sendTextToInput(cleanValue)
//
//                // 4. ถ้า Switch เป็น On (needsSubmit เป็นจริง) ให้จำลองการกดปุ่ม Submit/Search
//                if (needsSubmit) {
//                    // ✅ ใช้ KeyCode.ACTION_NEXT (รหัส -10006)
//                    // รหัสนี้จะไปสั่งให้แอปปลายทางทำ Action เช่น "ค้นหา" หรือ "ส่งข้อมูล" ทันที
//                    listener.onCodeInput(
//                        KeyCode.ACTION_NEXT,
//                        Constants.SUGGESTION_STRIP_COORDINATE,
//                        Constants.SUGGESTION_STRIP_COORDINATE,
//                        false
//                    )
//                }
//            }, 500L)
//
//
//        }
//    }


    // public stuff

    val isShowingMoreSuggestionPanel get() = moreSuggestionsView.isShowingInParent

    /** A connection back to the input method. */
    fun setListener(newListener: Listener, inputView: View) {
        listener = newListener
        moreSuggestionsView.listener = newListener
        moreSuggestionsView.mainKeyboardView = inputView.findViewById(R.id.keyboard_view)
    }

    fun setRtl(isRtlLanguage: Boolean) {
        val newLayoutDirection: Int
        if (!Settings.getValues().mVarToolbarDirection)
            newLayoutDirection = LAYOUT_DIRECTION_LOCALE
        else {
            newLayoutDirection = if (isRtlLanguage) LAYOUT_DIRECTION_RTL else LAYOUT_DIRECTION_LTR
            direction = if (isRtlLanguage) -1 else 1
            toolbarExpandKey.scaleX = (if (toolbarContainer.visibility != VISIBLE) -1f else 1f) * direction
        }
        layoutDirection = newLayoutDirection
        suggestionsStrip.layoutDirection = newLayoutDirection
    }

    fun setToolbarVisibility(toolbarVisible: Boolean) {
        val locked = isDeviceLocked(context)
        pinnedKeys.isVisible = !locked && !toolbarVisible
        suggestionsStrip.isVisible = locked || !toolbarVisible
        toolbarContainer.isVisible = !locked && toolbarVisible

        if (!locked && toolbarVisible) {
            toolbarContainer.post {
                (toolbarContainer as? android.widget.HorizontalScrollView)
                    ?.fullScroll(android.widget.HorizontalScrollView.FOCUS_RIGHT)
            }
        }

        if (DEBUG_SUGGESTIONS) {
            for (view in debugInfoViews) {
                view.visibility = suggestionsStrip.visibility
            }
        }

        toolbarExpandKey.scaleX = (if (toolbarVisible && !locked) 1f else -1f) * direction
    }

    fun setSuggestions(suggestions: SuggestedWords, isRtlLanguage: Boolean) {
        clear()
        setRtl(isRtlLanguage)
        suggestedWords = suggestions
        startIndexOfMoreSuggestions = layoutHelper.layoutAndReturnStartIndexOfMoreSuggestions(
            context, suggestedWords, suggestionsStrip, this
        )
        isExternalSuggestionVisible = false
        updateKeys()
    }

    fun setExternalSuggestionView(view: View?, addCloseButton: Boolean) {
        clear()
        isExternalSuggestionVisible = true

        if (addCloseButton) {
            val wrapper = LinearLayout(context)
            wrapper.layoutParams = LinearLayout.LayoutParams(suggestionsStrip.width - 30.dpToPx(resources), LayoutParams.MATCH_PARENT)
            wrapper.addView(view)
            suggestionsStrip.addView(wrapper)

            val closeButton = createToolbarKey(context, ToolbarKey.CLOSE_HISTORY)
            closeButton.layoutParams = toolbarKeyLayoutParams
            setupKey(closeButton, Settings.getValues().mColors)
            closeButton.setOnClickListener {
                listener.removeExternalSuggestions()
            }
            suggestionsStrip.addView(closeButton)
        } else {
            suggestionsStrip.addView(view)
        }

        if (Settings.getValues().mAutoHideToolbar) setToolbarVisibility(false)
    }

    fun setMoreSuggestionsHeight(remainingHeight: Int) {
        layoutHelper.setMoreSuggestionsHeight(remainingHeight)
    }

    fun dismissMoreSuggestionsPanel() {
        moreSuggestionsView.dismissPopupKeysPanel()
    }

    // overrides: necessarily public, but not used from outside

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        dismissMoreSuggestionsPanel()
        // Cleanup scanner popup to prevent camera leak
        scannerPopup?.dismiss()
        scannerPopup = null
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
        setToolbarButtonsActivatedStateOnPrefChange(pinnedKeys, key)
        setToolbarButtonsActivatedStateOnPrefChange(toolbar, key)
    }

    override fun onVisibilityChanged(view: View, visibility: Int) {
        super.onVisibilityChanged(view, visibility)
        // workaround for a bug with inline suggestions views that just keep showing up otherwise
        if (view === this)
            suggestionsStrip.visibility = visibility
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // Called by the framework when the size is known.
    }

    override fun dispatchPopulateAccessibilityEvent(event: AccessibilityEvent): Boolean {
        // Don't populate accessibility event with suggested words and voice key.
        return true
    }

    override fun onInterceptTouchEvent(motionEvent: MotionEvent): Boolean {
        if (isExternalSuggestionVisible) {
            return false
        }
        return moreSuggestionsView.shouldInterceptTouchEvent(motionEvent)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(motionEvent: MotionEvent): Boolean {
        moreSuggestionsView.touchEvent(motionEvent)
        return true
    }

    override fun onClick(view: View) {
        AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(KeyCode.NOT_SPECIFIED, this, HapticEvent.KEY_PRESS)
        val tag = view.tag

        if (tag is ToolbarKey) {
            // ✅ ตรวจ BARCODE_SCAN ก่อน เพราะ getCodeForToolbarKey จะคืน UNSPECIFIED
            if (tag == ToolbarKey.BARCODE_SCAN) {
                launchScanner()
                return
            }
            val code = getCodeForToolbarKey(tag)
            if (code != KeyCode.UNSPECIFIED) {
                Log.d(TAG, "click toolbar key $tag")
                listener.onCodeInput(code, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, false)
                if (tag === ToolbarKey.INCOGNITO) updateKeys()
                return
            }
        }
        if (view === toolbarExpandKey) {
            setToolbarVisibility(toolbarContainer.visibility != VISIBLE)
        }

        // tag for word views is set in SuggestionStripLayoutHelper
        if (tag is Int) {
            if (tag >= suggestedWords.size()) {
                return
            }
            val wordInfo = suggestedWords.getInfo(tag)
            listener.pickSuggestionManually(wordInfo)
        }
    }

    override fun onLongClick(view: View): Boolean {
        AudioAndHapticFeedbackManager.getInstance().performHapticFeedback(this, HapticEvent.KEY_LONG_PRESS)
        if (view.tag is ToolbarKey) {
            onLongClickToolbarKey(view)
            return true
        }
        return if (view is TextView && wordViews.contains(view)) {
            onLongClickSuggestion(view)
        } else {
            showMoreSuggestions()
        }
    }

    // -------------------------------------------------------------------------
    // Scanner: ใช้ PopupWindow-based scanner เพื่อรักษา InputConnection
    // Fallback เป็น Activity ถ้ายังไม่ได้ permission
    // -------------------------------------------------------------------------
    private var scannerPopup: helium314.keyboard.latin.scanner.BarcodeScannerPopup? = null

    private fun launchScanner() {
        android.util.Log.d("IchironScan", "Button Pressed - Launching Scanner!")

        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA)
            == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            // ✅ ใช้ Popup scanner — InputConnection ไม่ถูกตัดขาด
            // commitText() ทำงานได้ทันทีบนทุกอุปกรณ์
            showScannerPopup()
        } else {
            // Fallback: ใช้ Activity-based scanner สำหรับขอ permission ครั้งแรก
            val intent = Intent(context, BarcodeScannerActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    private fun showScannerPopup() {
        // Dismiss any existing popup first
        scannerPopup?.dismiss()
        scannerPopup = helium314.keyboard.latin.scanner.BarcodeScannerPopup(this) { scannedValue ->
            // IC is still valid because we never left the keyboard window!
            helium314.keyboard.latin.LatinIME.commitScanResultDirect(scannedValue)
        }
        scannerPopup?.show()
    }


    // actually private stuff

    private fun onLongClickToolbarKey(view: View) {
        val tag = view.tag as? ToolbarKey ?: return
        if (!Settings.getValues().mQuickPinToolbarKeys || view.parent === pinnedKeys) {
            val longClickCode = getCodeForToolbarKeyLongClick(tag)
            if (longClickCode != KeyCode.UNSPECIFIED) {
                listener.onCodeInput(longClickCode, Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE, false)
            }
        } else if (view.parent === toolbar) {
            val pinnedKeyView = pinnedKeys.findViewWithTag<View>(tag)
            if (pinnedKeyView == null) {
                addKeyToPinnedKeys(tag)
                toolbar.findViewWithTag<View>(tag).background = enabledToolKeyBackground
                addPinnedKey(context.prefs(), tag)
            } else {
                removePinnedKey(context.prefs(), tag)
                toolbar.findViewWithTag<View>(tag).background = defaultToolbarBackground.constantState?.newDrawable(resources)
                pinnedKeys.removeView(pinnedKeyView)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun onLongClickSuggestion(wordView: TextView): Boolean {
        var showIcon = true
        if (wordView.tag is Int) {
            val index = wordView.tag as Int
            if (index < suggestedWords.size() && suggestedWords.getInfo(index).mSourceDict == helium314.keyboard.latin.dictionary.Dictionary.DICTIONARY_USER_TYPED)
                showIcon = false
        }
        if (showIcon) {
            val icon = KeyboardIconsSet.instance.getNewDrawable(KeyboardIconsSet.NAME_BIN, context)!!
            Settings.getValues().mColors.setColor(icon, ColorType.REMOVE_SUGGESTION_ICON)
            val w = icon.intrinsicWidth
            val h = icon.intrinsicHeight
            wordView.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null)
            wordView.ellipsize = TextUtils.TruncateAt.END
            val downOk = AtomicBoolean(false)
            wordView.setOnTouchListener { _, motionEvent ->
                if (motionEvent.action == MotionEvent.ACTION_UP && downOk.get()) {
                    val x = motionEvent.x
                    val y = motionEvent.y
                    if (0 < x && x < w && 0 < y && y < h) {
                        removeSuggestion(wordView)
                        wordView.cancelLongPress()
                        wordView.isPressed = false
                        return@setOnTouchListener true
                    }
                } else if (motionEvent.action == MotionEvent.ACTION_DOWN) {
                    val x = motionEvent.x
                    val y = motionEvent.y
                    if (0 < x && x < w && 0 < y && y < h) {
                        downOk.set(true)
                    }
                }
                false
            }
        }
        if (DebugFlags.DEBUG_ENABLED && (isShowingMoreSuggestionPanel || !showMoreSuggestions())) {
            showSourceDict(wordView)
            return true
        }
        return showMoreSuggestions()
    }

    private fun showMoreSuggestions(): Boolean {
        if (suggestedWords.size() <= startIndexOfMoreSuggestions) {
            return false
        }
        if (!moreSuggestionsView.show(
                suggestedWords, startIndexOfMoreSuggestions, moreSuggestionsContainer, layoutHelper, this
            ))
            return false
        for (i in 0..<startIndexOfMoreSuggestions) {
            wordViews[i].isPressed = false
        }
        return true
    }

    private fun showSourceDict(wordView: TextView) {
        val word = wordView.text.toString()
        val index = wordView.tag as? Int ?: return
        if (index >= suggestedWords.size()) return
        val info = suggestedWords.getInfo(index)
        if (info.word != word) return

        val text = info.mSourceDict.mDictType + ":" + info.mSourceDict.mLocale
        if (isShowingMoreSuggestionPanel) {
            moreSuggestionsView.dismissPopupKeysPanel()
        }
        KeyboardSwitcher.getInstance().showToast(text, true)
    }

    private fun removeSuggestion(wordView: TextView) {
        val word = wordView.text.toString()
        listener.removeSuggestion(word)
        moreSuggestionsView.dismissPopupKeysPanel()
        val suggestedWordInfos = ArrayList<SuggestedWordInfo>()
        for (i in 0..<suggestedWords.size()) {
            val info = suggestedWords.getInfo(i)
            if (info.word != word) suggestedWordInfos.add(info)
        }
        suggestedWords.mRawSuggestions?.removeFirst { it.word == word }

        val newSuggestedWords = SuggestedWords(
            suggestedWordInfos, suggestedWords.mRawSuggestions, suggestedWords.typedWordInfo, suggestedWords.mTypedWordValid,
            suggestedWords.mWillAutoCorrect, suggestedWords.mIsObsoleteSuggestions, suggestedWords.mInputStyle, suggestedWords.mSequenceNumber
        )
        setSuggestions(newSuggestedWords, direction != 1)
        suggestionsStrip.isVisible = true

        if (this.suggestedWords.isEmpty && Settings.getValues().mAutoShowToolbar) {
            setToolbarVisibility(true)
        }
    }

    private fun clear() {
        suggestionsStrip.removeAllViews()
        if (DEBUG_SUGGESTIONS) removeAllDebugInfoViews()
        if (!toolbarContainer.isVisible)
            suggestionsStrip.isVisible = true
        dismissMoreSuggestionsPanel()
        for (word in wordViews) {
            word.setOnTouchListener(null)
        }
    }

    private fun removeAllDebugInfoViews() {
        for (debugInfoView in debugInfoViews) {
            val parent = debugInfoView.parent
            if (parent is ViewGroup) {
                parent.removeView(debugInfoView)
            }
        }
    }

    fun updateVoiceKey() {
        val show = Settings.getValues().mShowsVoiceInputKey
        toolbar.findViewWithTag<View>(ToolbarKey.VOICE)?.isVisible = show
        pinnedKeys.findViewWithTag<View>(ToolbarKey.VOICE)?.isVisible = show
    }

    private fun updateKeys() {
        updateVoiceKey()
        val settingsValues = Settings.getValues()

        val toolbarIsExpandable = settingsValues.mToolbarMode == ToolbarMode.EXPANDABLE
        if (settingsValues.mIncognitoModeEnabled) {
            toolbarExpandKey.setImageDrawable(incognitoIcon)
            toolbarExpandKey.isVisible = true
        } else {
            toolbarExpandKey.setImageDrawable(toolbarArrowIcon)
            toolbarExpandKey.isVisible = toolbarIsExpandable
        }

        val hideToolbarKeys = isDeviceLocked(context)
        toolbarExpandKey.setOnClickListener(if (hideToolbarKeys || !toolbarIsExpandable) null else this)
        pinnedKeys.visibility = if (hideToolbarKeys) GONE else suggestionsStrip.visibility
        isExternalSuggestionVisible = false
    }

    private fun addKeyToPinnedKeys(pinnedKey: ToolbarKey) {
        val original = toolbar.findViewWithTag<ImageButton>(pinnedKey) ?: return
        val copy = ImageButton(context, null, R.attr.suggestionWordStyle)
        copy.tag = pinnedKey
        copy.scaleType = original.scaleType
        copy.scaleX = original.scaleX
        copy.scaleY = original.scaleY
        copy.contentDescription = original.contentDescription
        copy.setImageDrawable(original.drawable)
        copy.layoutParams = original.layoutParams
        copy.isActivated = original.isActivated
        setupKey(copy, Settings.getValues().mColors)
        pinnedKeys.addView(copy)
    }

    private fun setupKey(view: ImageButton, colors: Colors) {
        view.setOnClickListener(this)
        view.setOnLongClickListener(this)
        colors.setColor(view, ColorType.TOOL_BAR_KEY)
        colors.setBackground(view, ColorType.STRIP_BACKGROUND)
    }

    companion object {
        @JvmField
        var DEBUG_SUGGESTIONS = false
        private const val DEBUG_INFO_TEXT_SIZE_IN_DIP = 6.5f
        private val TAG = SuggestionStripView::class.java.simpleName
    }
}
