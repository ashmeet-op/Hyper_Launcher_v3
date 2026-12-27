package com.ashmeet.hyperbackend.customcontrols.keyboard;

import static android.content.Context.INPUT_METHOD_SERVICE;
import static com.ashmeet.hyperbackend.game.platform.Platform.PLATFORM;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.text.Editable;
import android.text.Selection;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.ashmeet.hyperbackend.CallbackBridge;
import com.ashmeet.hyperlauncher.instances.Instances;

import net.ashmeet.hyperlauncher.R;

@SuppressWarnings("unused")
public class TouchCharInput extends androidx.appcompat.widget.AppCompatEditText {
    public static final String TEXT_FILLER = "                              ";
    public TouchCharInput(@NonNull Context context) {
        this(context, null);
    }
    public TouchCharInput(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, R.attr.editTextStyle);
    }
    public TouchCharInput(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mIsHorizonMode = com.ashmeet.hyperlauncher.utils.horizon.HorizonUtils.isHorizonInstance(Instances.loadSelectedInstance());
        setup();
    }

    private boolean mIsDoingInternalChanges = false;
    private boolean mIsHorizonMode;
    private final CharacterSenderStrategy mCharacterSender = new LwjglCharSender();

    public void setHorizonMode(boolean horizonMode) {
        mIsHorizonMode = horizonMode;
    }

    public boolean isHorizonMode() {
        return mIsHorizonMode;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (mIsHorizonMode && event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_DEL) {
                CallbackBridge.sendKeyPress(com.ashmeet.hyperbackend.LwjglGlfwKeycode.GLFW_KEY_BACKSPACE);
                return true;
            }
            int glfwKey = com.ashmeet.hyperbackend.game.platform.backend.HyperBackend.androidToGlfw(event.getKeyCode());
            if (glfwKey != 0) {
                CallbackBridge.sendKeyPress(glfwKey);
                // Stop here for Enter, or the editor action listener sends it again
                if (event.getKeyCode() == KeyEvent.KEYCODE_ENTER) return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DEL) {
            CallbackBridge.sendKeyPress(KeyEvent.KEYCODE_DEL);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) {
            disable();
        }
    }

    @Override
    public boolean onKeyPreIme(final int keyCode, final KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
            disable();
        }
        return super.onKeyPreIme(keyCode, event);
    }

    private Activity getActivity() {
        Context context = getContext();
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    public void switchKeyboardState(){
        if( isEnabled() && hasFocus() ){
            clear();
            disable();
        } else{
            setKeyboardState(true, null);
        }
    }

    public void setKeyboardState(boolean state){
        setKeyboardState(state, null);
    }

    @SuppressWarnings("deprecation")
    public void setKeyboardState(boolean state, String initialText){
        if(!state){
            clear();
            disable();
        }else{
            enable();
            mIsDoingInternalChanges = true;
            Editable editable = getEditableText();
            editable.clear();
            if (initialText != null && !initialText.isEmpty()) {
                editable.append(initialText);
                PLATFORM.sendBulkUnicodeEvent(initialText, CallbackBridge.getCurrentMods());
            } else if (!mIsHorizonMode) {
                editable.append(TEXT_FILLER);
            }
            Selection.setSelection(editable, editable.length());
            mIsDoingInternalChanges = false;
            post(() -> {
                setFocusableInTouchMode(true);
                requestFocus();
                InputMethodManager imm = (InputMethodManager) getContext().getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) {

                    imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
                }
            });
        }
    }

    public void clear(){
        mIsDoingInternalChanges = true;
        Editable editable = getEditableText();
        editable.clear();
        if (!mIsHorizonMode) {
            editable.append(TEXT_FILLER);
            Selection.setSelection(editable, TEXT_FILLER.length());
        }
        mIsDoingInternalChanges = false;
    }

    public void enable(){
        setEnabled(true);
        setFocusable(true);
        setVisibility(VISIBLE);
        requestFocus();
        notifyHorizonActivityKeyboard(true);
    }

    public void disable(){
        clear();
        // Hide the keyboard while the view is still attached and focused
        hideKeyboard();
        setVisibility(GONE);
        clearFocus();
        setEnabled(false);
        notifyHorizonActivityKeyboard(false);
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

    private void notifyHorizonActivityKeyboard(boolean active) {
        if (!mIsHorizonMode) return;
        Activity activity = getActivity();
        if (activity != null) {
            try {
                java.lang.reflect.Method m = activity.getClass().getMethod("notifyKeyboardState", boolean.class);
                m.invoke(activity, active);
            } catch (Throwable ignored) {}
        }
    }

    private void sendEnter(){
        CallbackBridge.sendKeyPress(KeyEvent.KEYCODE_ENTER);
        mCharacterSender.sendEnter();
        clear();
    }

    private void setup(){
        addTextChangedListener(new InputTextWatcher());
        setOnEditorActionListener((textView, i, keyEvent) -> {
            if (mIsHorizonMode) {
                CallbackBridge.sendKeyPress(com.ashmeet.hyperbackend.LwjglGlfwKeycode.GLFW_KEY_ENTER);
                clear();
                hideKeyboard();
                return true;
            }
            sendEnter();
            disable();
            return false;
        });
        clear();
        disable();
    }

    public CharacterSenderStrategy getmCharacterSender() {
        return mCharacterSender;
    }

    private class InputTextWatcher implements android.text.TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {}

        @Override
        public void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
            if(mIsDoingInternalChanges) return;

            if (!mIsHorizonMode) {
                for(int i=0; i < lengthBefore; ++i){
                    CallbackBridge.sendKeyPress(KeyEvent.KEYCODE_DEL);
                }
            }

            String addedText = text.subSequence(start, start + lengthAfter).toString();
            if (!addedText.isEmpty()) {
                PLATFORM.sendBulkUnicodeEvent(addedText, CallbackBridge.getCurrentMods());
            }

            if (mIsHorizonMode) {
                mIsDoingInternalChanges = true;
                getEditableText().clear();
                mIsDoingInternalChanges = false;
            }
        }

        @Override
        public void afterTextChanged(Editable editable) {
            if(mIsDoingInternalChanges) return;

            if (!mIsHorizonMode && editable.length() < 1) clear();
        }
    }
}