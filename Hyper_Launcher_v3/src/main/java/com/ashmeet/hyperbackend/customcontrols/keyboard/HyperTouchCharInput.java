package com.ashmeet.hyperbackend.customcontrols.keyboard;

import static android.content.Context.INPUT_METHOD_SERVICE;
import static com.ashmeet.hyperbackend.game.platform.Platform.PLATFORM;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.util.Log;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.ashmeet.hyperbackend.CallbackBridge;
import com.ashmeet.hyperbackend.game.platform.backend.HyperBackend;

import net.ashmeet.hyperlauncher.R;

/** Soft keyboard input for the Hyper (Horizon) backend only. */
public class HyperTouchCharInput extends androidx.appcompat.widget.AppCompatEditText {
    private static final String TAG = "HyperTouchCharInput";
    private static final long RELEASE_DELAY_MS = 100;

    private boolean mIsClearing = false;

    public HyperTouchCharInput(@NonNull Context context) {
        this(context, null);
    }

    public HyperTouchCharInput(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, R.attr.editTextStyle);
    }

    public HyperTouchCharInput(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setup();
    }

    private void setup() {
        addTextChangedListener(new HyperTextWatcher());
        setOnEditorActionListener((view, actionId, event) -> {
            tapKey(KeyEvent.KEYCODE_ENTER);
            clear();
            hideKeyboard();
            return true;
        });
        disable();
    }

    // ---- Keys ----

    private void tapKey(int keyCode) {
        sendKey(keyCode, 1);
        sendKey(keyCode, 0);
    }

    /** Takes an Android keycode. The release is delayed so it isn't in the same frame as the press. */
    private void sendKey(int keyCode, int state) {
        int mods = CallbackBridge.getCurrentMods();
        Runnable send = () -> {
            boolean accepted = PLATFORM.sendKeyEvent(keyCode, state, mods);
            Log.d(TAG, "key=" + keyCode + " state=" + state + " accepted=" + accepted);
        };
        if (state == 0) postDelayed(send, RELEASE_DELAY_MS);
        else send.run();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        int action = event.getAction();
        boolean isPressOrRelease = action == KeyEvent.ACTION_DOWN || action == KeyEvent.ACTION_UP;

        // BACK is left to onKeyPreIme; printable keys go through the text watcher
        if (isPressOrRelease && code != KeyEvent.KEYCODE_BACK) {
            if (code == KeyEvent.KEYCODE_NUMPAD_ENTER) code = KeyEvent.KEYCODE_ENTER;
            boolean isSpecial = code == KeyEvent.KEYCODE_ENTER || event.getUnicodeChar() == 0;
            if (isSpecial && HyperBackend.androidToGlfw(code) != 0) {
                sendKey(code, action == KeyEvent.ACTION_DOWN ? 1 : 0);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public InputConnection onCreateInputConnection(@NonNull EditorInfo outAttrs) {
        InputConnection base = super.onCreateInputConnection(outAttrs);
        if (base == null) return null;

        outAttrs.inputType = InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        outAttrs.imeOptions = EditorInfo.IME_ACTION_DONE
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | EditorInfo.IME_FLAG_NO_FULLSCREEN;

        return new InputConnectionWrapper(base, true) {
            @Override
            public boolean deleteSurroundingText(int before, int after) {
                if (before > 0) {
                    for (int i = 0; i < before; i++) tapKey(KeyEvent.KEYCODE_DEL);
                    return true;
                }
                return super.deleteSurroundingText(before, after);
            }

            @Override
            public boolean deleteSurroundingTextInCodePoints(int before, int after) {
                if (before > 0) return deleteSurroundingText(before, after);
                return super.deleteSurroundingTextInCodePoints(before, after);
            }
        };
    }

    // ---- Keyboard state ----

    public void switchKeyboardState() {
        if (isEnabled() && hasFocus()) disable();
        else setKeyboardState(true, null);
    }

    @SuppressWarnings("unused")
    public void setKeyboardState(boolean state) {
        setKeyboardState(state, null);
    }

    @SuppressWarnings("deprecation")
    public void setKeyboardState(boolean state, @Nullable String initialText) {
        if (!state) {
            disable();
            return;
        }
        enable();
        if (initialText != null && !initialText.isEmpty()) {
            PLATFORM.sendBulkUnicodeEvent(initialText, CallbackBridge.getCurrentMods());
        }
        post(() -> {
            requestFocus();
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    public void clear() {
        mIsClearing = true;
        Editable editable = getEditableText();
        if (editable != null) editable.clear();
        mIsClearing = false;
    }

    public void enable() {
        setEnabled(true);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setVisibility(VISIBLE);
        requestFocus();
        notifyActivityKeyboard(true);
    }

    public void disable() {
        clear();
        hideKeyboard();
        setVisibility(GONE);
        clearFocus();
        setEnabled(false);
        notifyActivityKeyboard(false);
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) disable();
    }

    @Override
    public boolean onKeyPreIme(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
            disable();
        }
        return super.onKeyPreIme(keyCode, event);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && getWindowToken() != null) {
            imm.hideSoftInputFromWindow(getWindowToken(), 0);
        }
        Activity activity = getActivity();
        if (activity != null) {
            WindowCompat.getInsetsController(activity.getWindow(), this).hide(WindowInsetsCompat.Type.ime());
        }
    }

    private Activity getActivity() {
        Context context = getContext();
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private void notifyActivityKeyboard(boolean active) {
        Activity activity = getActivity();
        if (activity == null) return;
        try {
            activity.getClass().getMethod("notifyKeyboardState", boolean.class).invoke(activity, active);
        } catch (Throwable ignored) {}
    }

    // ---- Typed text ----

    private class HyperTextWatcher implements TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
            if (mIsClearing) return;

            String added = text.subSequence(start, start + lengthAfter).toString();
            boolean enter = added.indexOf('\n') >= 0;
            if (enter) added = added.replace("\n", "");

            if (!added.isEmpty()) {
                PLATFORM.sendBulkUnicodeEvent(added, CallbackBridge.getCurrentMods());
            }
            if (enter) tapKey(KeyEvent.KEYCODE_ENTER);
        }

        @Override
        public void afterTextChanged(Editable editable) {
            if (!mIsClearing && editable.length() > 0) clear();
        }
    }
}