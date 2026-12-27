package com.ashmeet.hyperlauncher.android

import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.Selection
import android.text.Spanned
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.widget.AppCompatEditText
import kotlin.math.max
import kotlin.math.min

/**
 * The editor behind the on-screen keyboard: an EditText the player never sees (the game draws the
 * field, and the window's surface is the game's), holding a copy of the game's focused text field,
 * so the keyboard works as in any app (suggestions, autocorrect, swipe, its clipboard) instead of
 * sending NativeActivity's key events. Each edit goes to the game whole, text and selection
 * (onMirrorEdit); the game's own changes (Tab, the history, a line sent) come back through update
 * and go in without coming back as an edit. The keyboard's action key and the keys only the game
 * has a use for (the history's arrows, Backspace with nothing to delete) go to the game as such.
 * Used on the UI thread only (StarlingActivity's showTextMirror and the rest).
 */
class TextMirror internal constructor(context: Context) : AppCompatEditText(context) {
    private val keyboard: InputMethodManager =
        context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    /** The flags last set (the keyboard's kind of text), -1 before the first.  */
    private var flags = -1

    /** The game field's maximum length in code points, 0 for none (the Limit filter).  */
    private var maxLength = 0

    /** The game's last update, which the edits after it say they saw.  */
    private var generation = 0

    /** The game's own text going in: no edit goes back for it, no limit cuts it.  */
    private var muted = false

    /** An edit waits to be sent, at the end of the keyboard's batch of changes.  */
    private var reportPosted = false

    /** Set at the end of the constructor: EditText's own calls the overrides before.  */
    private val ready: Boolean

    private val report = Runnable {
        reportPosted = false
        report()
    }

    /** Focused, holding the game's field, and the keyboard up.  */
    fun show(
        text: String,
        cursor: Int,
        anchor: Int,
        maxLength: Int,
        flags: Int,
        generation: Int,
    ) {
        isFocusable = true
        isFocusableInTouchMode = true
        update(text, cursor, anchor, maxLength, flags, generation)
        requestFocus()
        removeCallbacks(showKeyboard)
        showTries = 0
        showKeyboard.run()
    }

    /** showKeyboard's attempts so far.  */
    private var showTries = 0

    /** The keyboard up: Android refuses until it serves the newly focused editor, a moment on.  */
    private val showKeyboard: Runnable = object : Runnable {
        override fun run() {
            if (hasFocus() && (!keyboard.showSoftInput(this@TextMirror, 0)) && (++showTries < 10)) {
                postDelayed(this, 50)
            }
        }
    }

    init {
        background = null
        setTextColor(Color.TRANSPARENT)
        highlightColor = Color.TRANSPARENT
        isCursorVisible = false
        // Focusable only while shown, so the focus never comes back to it on its own.
        isFocusable = false
        isFocusableInTouchMode = false
        filters = arrayOf<InputFilter>(Limit())
        addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

                override fun afterTextChanged(s: Editable?) {
                    changed()
                }
            },
        )
        setOnEditorActionListener { _, _, event ->
            if (event != null) {
                // An Enter key in a field of several lines: the line break.
                return@setOnEditorActionListener false
            }
            flush()
            onMirrorAction()
            true
        }
        ready = true
    }

    /**
     * The game's field as it is now: its text, the cursor and the selection's other end in code
     * points (-1 to keep the editor's own), its maximum length in code points (0 for none) and the
     * flags. `generation` numbers it, and the edits after it say they saw it. Edits not yet sent
     * go first: the game keeps them over its own change.
     */
    fun update(
        text: String,
        cursor: Int,
        anchor: Int,
        maxLength: Int,
        flags: Int,
        generation: Int,
    ) {
        flush()
        this.generation = generation
        this.maxLength = maxLength
        val restart: Boolean
        muted = true
        try {
            val editable = getText()
            val same = editable.toString() == text
            if (!same) {
                // The keyboard's word in progress ends with the text it was in.
                BaseInputConnection.removeComposingSpans(editable!!)
                editable.replace(0, editable.length, text)
            }
            if (cursor >= 0) {
                Selection.setSelection(editable, index(text, anchor), index(text, cursor))
            }
            // A new kind of text restarts the keyboard; new text does too, so it reads it again.
            restart = !setKind(flags) && !same
        } finally {
            muted = false
        }
        if (restart) {
            keyboard.restartInput(this)
        }
    }

    /** Put away with the keyboard, the edits not yet sent sent.  */
    fun hide() {
        flush()
        removeCallbacks(showKeyboard)
        if (hasFocus()) {
            keyboard.hideSoftInputFromWindow(windowToken, 0)
        }
        // Clears the focus too.
        isFocusable = false
        isFocusableInTouchMode = false
    }

    /** The keyboard's kind of text for `flags`; true when it changed (and the keyboard restarted).  */
    private fun setKind(flags: Int): Boolean {
        if (flags == this.flags) {
            return false
        }
        this.flags = flags
        var type = InputType.TYPE_CLASS_TEXT
        if ((flags and PASSWORD) != 0) {
            type = type or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        // Commands, names and searches: no suggestions, so no autocorrect either.
        type = type or if ((flags and SUGGEST) != 0)
            InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        else
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        if ((flags and MULTILINE) != 0) {
            type = type or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        // No full-screen editor in landscape: the game's field is the one on screen.
        var options = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        if ((flags and PASSWORD) != 0) {
            options = options or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        }
        options =
            options or if ((flags and MULTILINE) != 0) EditorInfo.IME_FLAG_NO_ENTER_ACTION else flags ushr 8
        imeOptions = options
        val start = selectionStart
        val end = selectionEnd
        // Restarts the keyboard, and may set the text again.
        inputType = type
        val length = text?.length ?: 0
        Selection.setSelection(
            text, max(0, min(start, length)),
            max(0, min(end, length))
        )
        return true
    }

    override fun onSelectionChanged(start: Int, end: Int) {
        super.onSelectionChanged(start, end)
        changed()
    }

    /** An edit: sent once the keyboard's batch of changes is done.  */
    private fun changed() {
        if (!ready || muted || reportPosted) {
            return
        }
        reportPosted = true
        post(report)
    }

    /** The edit waiting, now: before the game's own change, its Enter or a key for it.  */
    private fun flush() {
        if (reportPosted) {
            removeCallbacks(report)
            reportPosted = false
            report()
        }
    }

    private fun report() {
        val text = text?.toString() ?: ""
        val length = text.length
        // Selection's start is the end that stays (the anchor), its end the cursor.
        val anchor = max(0, min(selectionStart, length))
        val cursor = max(0, min(selectionEnd, length))
        onMirrorEdit(
            text, text.codePointCount(0, cursor), text.codePointCount(0, anchor),
            generation
        )
    }

    override fun onCreateInputConnection(info: EditorInfo): InputConnection? {
        val connection = super.onCreateInputConnection(info) ?: return null
        return object : InputConnectionWrapper(connection, true) {
            override fun sendKeyEvent(event: KeyEvent): Boolean {
                return key(event)
            }
        }
    }

    /**
     * A key the keyboard sent (Enter, Backspace, arrows, digits on some keyboards). Sent on, it
     * would reach the game first as a key (NativeActivity's input queue takes the window's
     * events) and never the editor: the keys only the game has a use for go to it, the rest edit
     * the editor here.
     */
    @Suppress("SameReturnValue")
    private fun key(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val code = event.keyCode
        val game: Boolean
        when (code) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if ((flags and MULTILINE) == 0) {
                    if (down) {
                        flush()
                        onMirrorAction()
                    }
                    return true
                }
                game = false
            }

            KeyEvent.KEYCODE_DEL ->                 // With nothing before the cursor: the game's Backspace.
                game = (selectionStart == selectionEnd) && (selectionEnd <= 0)

            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ESCAPE -> game =
                true

            else -> game = false
        }
        if (game) {
            if (down) {
                flush()
                onMirrorKey(code)
            }
            return true
        }
        dispatchKeyEvent(event)
        return true
    }

    /** The game field's maximum length in code points (InputFilter.LengthFilter counts UTF-16).  */
    private inner class Limit : InputFilter {
        override fun filter(
            source: CharSequence,
            start: Int,
            end: Int,
            dest: Spanned,
            dstart: Int,
            dend: Int,
        ): CharSequence? {
            if ((muted) || (maxLength <= 0)) {
                return null
            }
            val kept = (Character.codePointCount(dest, 0, dest.length)
                    - Character.codePointCount(dest, dstart, dend))
            val room = maxLength - kept
            if (Character.codePointCount(source, start, end) <= room) {
                return null
            }
            if (room <= 0) {
                return ""
            }
            return source.subSequence(start, Character.offsetByCodePoints(source, start, room))
        }
    }

    companion object {
        /** The game's flags (game/touch/text_mirror.rs): autocorrect and suggestions, else none.  */
        const val SUGGEST: Int = 1

        /** Several lines: Enter is a line break, not the action key.  */
        const val MULTILINE: Int = 2

        /** Password: no suggestions, personalized learning or extracted plaintext editor.  */
        const val PASSWORD: Int = 4

        /**
         * The text after an edit, the cursor and the selection's other end (in code points), and the
         * game's update the edit was made on (android_lib.rs).
         */
        @Suppress("KotlinJniMissingFunction")
        private external fun onMirrorEdit(text: String?, cursor: Int, anchor: Int, generation: Int)

        /** The keyboard's action key (Send, Done, Next...): the field's Enter.  */
        @Suppress("KotlinJniMissingFunction")
        private external fun onMirrorAction()

        /** A key for the game, KeyEvent.KEYCODE_*.  */
        @Suppress("KotlinJniMissingFunction")
        private external fun onMirrorKey(keyCode: Int)

        /** The UTF-16 index of code point `points` of `text`.  */
        private fun index(text: String, points: Int): Int {
            val count = text.codePointCount(0, text.length)
            return text.offsetByCodePoints(0, max(0, min(points, count)))
        }
    }
}
