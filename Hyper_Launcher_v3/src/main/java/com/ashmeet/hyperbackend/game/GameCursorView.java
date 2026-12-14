package com.ashmeet.hyperbackend.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.PointerIcon;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import net.ashmeet.hyperlauncher.R;
import com.ashmeet.hyperlauncher.utils.HyperUtils;
import com.ashmeet.hyperbackend.customcontrols.ControlLayout;
import com.ashmeet.hyperbackend.game.platform.Platform;
import com.ashmeet.hyperbackend.game.platform.cursor.CursorUtils;
import com.ashmeet.hyperbackend.game.platform.cursor.PlatformCursor;
import com.ashmeet.hyperbackend.game.platform.cursor.PlatformCursorImplementor;

public class GameCursorView extends View implements PlatformCursorImplementor {
    private final Paint customCursorPaint = new Paint();
    private final Drawable cursorDrawable;
    private boolean noDraw = false;
    private float mouseScale = 1f;

    public GameCursorView(Context context, AttributeSet attrs, int defStyleAttr) {
        this(context, attrs, defStyleAttr, 0);
    }

    public GameCursorView(Context context) {
        this(context, null);
    }

    public GameCursorView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GameCursorView(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        customCursorPaint.setFilterBitmap(true);
        customCursorPaint.setAntiAlias(true);
        customCursorPaint.setDither(true);
        PlatformCursor launcherCursor = null;
        try {
            launcherCursor = CursorUtils.loadStandardCursor(context, 0);
        } catch (Throwable ignored) {}

        if (launcherCursor != null && launcherCursor.bitmap != null && !launcherCursor.bitmap.isRecycled()) {
            BitmapDrawable bd = new BitmapDrawable(context.getResources(), launcherCursor.bitmap);
            bd.setFilterBitmap(true);
            cursorDrawable = bd;
            cursorDrawable.setBounds(0, 0, launcherCursor.bitmap.getWidth(), launcherCursor.bitmap.getHeight());
        } else {
            cursorDrawable = ContextCompat.getDrawable(context, R.drawable.img_mouse_pointer_arrow);
            assert cursorDrawable != null;
            if (cursorDrawable instanceof BitmapDrawable) {
                cursorDrawable.setFilterBitmap(true);
            }
            int size = (int) HyperUtils.dpToPx(24);
            cursorDrawable.setBounds(0, 0, size, (int) (size * ((float) cursorDrawable.getIntrinsicHeight() / cursorDrawable.getIntrinsicWidth())));
        }
    }

    private GameView findGameView() {
        if (getParent() instanceof GameView) {
            return (GameView) getParent();
        }
        if (getParent() instanceof ControlLayout) {
            GameView gv = ((ControlLayout) getParent()).getGameSurface();
            if (gv != null) return gv;
        }
        if (getParent() instanceof View) {
            View root = ((View) getParent()).getRootView();
            if (root != null) {
                View gv = root.findViewById(R.id.main_game_render_view);
                if (gv instanceof GameView) {
                    return (GameView) gv;
                }
            }
        }
        return Platform.getHostView();
    }

    private double getCursorRatioX() {
        GameView gameView = findGameView();
        if (gameView != null && gameView.cursorRatioX > 0) {
            return gameView.cursorRatioX;
        }
        int windowWidth = GameView.getWindowWidth();
        int currentWidth = gameView != null ? gameView.getWidth() : getWidth();
        if (windowWidth > 0 && currentWidth > 0) {
            return (double) currentWidth / windowWidth;
        }
        return 1.0;
    }

    private double getCursorRatioY() {
        GameView gameView = findGameView();
        if (gameView != null && gameView.cursorRatioY > 0) {
            return gameView.cursorRatioY;
        }
        int windowHeight = GameView.getWindowHeight();
        int currentHeight = gameView != null ? gameView.getHeight() : getHeight();
        if (windowHeight > 0 && currentHeight > 0) {
            return (double) currentHeight / windowHeight;
        }
        return 1.0;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (noDraw) return;
        GameView gameView = findGameView();
        double ratioX = gameView != null ? gameView.cursorRatioX : getCursorRatioX();
        double ratioY = gameView != null ? gameView.cursorRatioY : getCursorRatioY();

        int dx = (int) (Platform.cursorX * ratioX);
        int dy = (int) (Platform.cursorY * ratioY);
        int saveCount = canvas.save();
        canvas.translate(dx, dy);

        PlatformCursor cursor = Platform.getCursor();
        float desiredSizePx = HyperUtils.dpToPx(24f) * mouseScale;

        if (cursor == null || cursor.bitmap == null || cursor.bitmap.isRecycled()) {
            float drawScale = (cursorDrawable != null && cursorDrawable.getIntrinsicWidth() > 0)
                    ? desiredSizePx / cursorDrawable.getIntrinsicWidth() : 1f;
            canvas.scale(drawScale, drawScale);
            if (cursorDrawable != null) cursorDrawable.draw(canvas);
        } else {
            float drawScale = desiredSizePx / (float) Math.max(1, cursor.bitmap.getWidth());
            canvas.scale(drawScale, drawScale);
            canvas.drawBitmap(cursor.bitmap, -cursor.hotX, -cursor.hotY, customCursorPaint);
        }
        canvas.restoreToCount(saveCount);
    }

    @Override
    public void onCursorPosition() {
        if (!noDraw) post(this::invalidate);
    }

    @Override
    public void onCursorChanged() {
        post(() -> {
            invalidate();
            updatePointerIcon();
        });
    }

    @Override
    public void onGrabState(boolean isGrabbing) {
        noDraw = isGrabbing;
        post(() -> {
            invalidate();
            updatePointerIcon();
        });
    }

    public void updatePointerIcon() {
        PointerIcon nullIcon = PointerIcon.getSystemIcon(getContext(), PointerIcon.TYPE_NULL);
        setPointerIcon(nullIcon);
        if (getParent() instanceof View) {
            ((View) getParent()).setPointerIcon(nullIcon);
        }
    }

    public void setCursorScale(float scale) {
        this.mouseScale = scale;
    }

    public void drawCursorToCanvas(Canvas canvas, float scaleX, float scaleY) {
        if (noDraw) return;
        int saveCount = canvas.save();
        float x = (float) (Platform.cursorX * scaleX);
        float y = (float) (Platform.cursorY * scaleY);
        canvas.translate(x, y);
        canvas.scale(mouseScale * scaleX, mouseScale * scaleY);
        PlatformCursor cursor = Platform.getCursor();
        if (cursor == null || cursor.bitmap == null || cursor.bitmap.isRecycled()) {
            cursorDrawable.draw(canvas);
        } else {
            canvas.drawBitmap(cursor.bitmap, -cursor.hotX, -cursor.hotY, customCursorPaint);
        }
        canvas.restoreToCount(saveCount);
    }

    @Override
    public Context getImplementorContext() {
        return getContext();
    }
}
