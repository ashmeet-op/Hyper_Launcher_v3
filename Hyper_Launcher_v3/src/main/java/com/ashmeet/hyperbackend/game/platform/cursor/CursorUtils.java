package com.ashmeet.hyperbackend.game.platform.cursor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;

import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences;

import net.ashmeet.hyperlauncher.R;
import com.ashmeet.hyperlauncher.utils.HyperUtils;

public class CursorUtils {
    public static PlatformCursor loadStandardCursor(Context context, int shapeName) {
        String customPath = null;
        int customHotX = -1;
        int customHotY = -1;

        switch (shapeName) {
            case 0:
                customPath = LauncherPreferences.PREF_POINTER_ICON_PATH_ARROW;
                customHotX = LauncherPreferences.PREF_POINTER_HOTSPOT_X_ARROW;
                customHotY = LauncherPreferences.PREF_POINTER_HOTSPOT_Y_ARROW;
                if (customPath == null) {
                    customPath = LauncherPreferences.PREF_POINTER_ICON_PATH;
                    customHotX = LauncherPreferences.PREF_POINTER_HOTSPOT_X;
                    customHotY = LauncherPreferences.PREF_POINTER_HOTSPOT_Y;
                }
                break;
            case 1:
                customPath = LauncherPreferences.PREF_POINTER_ICON_PATH_IBEAM;
                customHotX = LauncherPreferences.PREF_POINTER_HOTSPOT_X_IBEAM;
                customHotY = LauncherPreferences.PREF_POINTER_HOTSPOT_Y_IBEAM;
                break;
            case 2:
                customPath = LauncherPreferences.PREF_POINTER_ICON_PATH_CROSSHAIR;
                customHotX = LauncherPreferences.PREF_POINTER_HOTSPOT_X_CROSSHAIR;
                customHotY = LauncherPreferences.PREF_POINTER_HOTSPOT_Y_CROSSHAIR;
                break;
            case 3:
                customPath = LauncherPreferences.PREF_POINTER_ICON_PATH_HAND;
                customHotX = LauncherPreferences.PREF_POINTER_HOTSPOT_X_HAND;
                customHotY = LauncherPreferences.PREF_POINTER_HOTSPOT_Y_HAND;
                break;
            case 4:
                customPath = LauncherPreferences.PREF_POINTER_ICON_PATH_HRESIZE;
                customHotX = LauncherPreferences.PREF_POINTER_HOTSPOT_X_HRESIZE;
                customHotY = LauncherPreferences.PREF_POINTER_HOTSPOT_Y_HRESIZE;
                break;
            case 5:
                customPath = LauncherPreferences.PREF_POINTER_ICON_PATH_VRESIZE;
                customHotX = LauncherPreferences.PREF_POINTER_HOTSPOT_X_VRESIZE;
                customHotY = LauncherPreferences.PREF_POINTER_HOTSPOT_Y_VRESIZE;
                break;
            case 6:
                customPath = LauncherPreferences.PREF_POINTER_ICON_PATH_ALL_RESIZE;
                customHotX = LauncherPreferences.PREF_POINTER_HOTSPOT_X_ALL_RESIZE;
                customHotY = LauncherPreferences.PREF_POINTER_HOTSPOT_Y_ALL_RESIZE;
                break;
            case 7:
                customPath = LauncherPreferences.PREF_POINTER_ICON_PATH_NOT_ALLOWED;
                customHotX = LauncherPreferences.PREF_POINTER_HOTSPOT_X_NOT_ALLOWED;
                customHotY = LauncherPreferences.PREF_POINTER_HOTSPOT_Y_NOT_ALLOWED;
                break;
        }

        Bitmap bitmap = null;
        if (customPath != null) {
            try {
                bitmap = BitmapFactory.decodeFile(customPath);
            } catch (Exception e) {
                //noinspection CallToPrintStackTrace
                e.printStackTrace();
            }
        }

        if (bitmap == null) {
            int drawableId = 0;
            switch (shapeName) {
                case 0: drawableId = R.drawable.img_mouse_pointer_arrow; break;
                case 1: drawableId = R.drawable.img_mouse_pointer_ibeam; break;
                case 2: drawableId = R.drawable.img_mouse_pointer_crosshair; break;
                case 3: drawableId = R.drawable.img_mouse_pointer_link; break;
                case 4: drawableId = R.drawable.img_mouse_pointer_resize_ew; break;
                case 5: drawableId = R.drawable.img_mouse_pointer_resize_ns; break;
                case 6: drawableId = R.drawable.img_mouse_pointer_resize_move; break;
                case 7: drawableId = R.drawable.img_mouse_pointer_not_allowed; break;
            }

            if (drawableId != 0) {
                Drawable drawable = ContextCompat.getDrawable(context, drawableId);
                if (drawable != null) {
                    int targetSize = (int) Math.max(HyperUtils.dpToPx(64), 128);
                    int width = targetSize;
                    int height = targetSize;
                    if (drawable.getIntrinsicWidth() > 0 && drawable.getIntrinsicHeight() > 0) {
                        float aspect = (float) drawable.getIntrinsicHeight() / drawable.getIntrinsicWidth();
                        height = (int) (width * aspect);
                    }
                    bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    Canvas canvas = new Canvas(bitmap);
                    drawable.setBounds(0, 0, width, height);
                    drawable.draw(canvas);
                }
            }
        }

        if (bitmap == null) return null;

        int maxTargetSize = (int) Math.max(HyperUtils.dpToPx(64), 256);
        if (bitmap.getWidth() > maxTargetSize || bitmap.getHeight() > maxTargetSize) {
            float scale = (float) maxTargetSize / Math.max(bitmap.getWidth(), bitmap.getHeight());
            bitmap = Bitmap.createScaledBitmap(bitmap, Math.max(1, (int) (bitmap.getWidth() * scale)), Math.max(1, (int) (bitmap.getHeight() * scale)), true);
        }

        int hotX, hotY;
        if (customHotX != -1 && customHotY != -1) {
            hotX = (int) (bitmap.getWidth() * (customHotX / 100f));
            hotY = (int) (bitmap.getHeight() * (customHotY / 100f));
        } else {
            if (shapeName == 1 || shapeName == 2 || shapeName == 4 || shapeName == 5 || shapeName == 6 || shapeName == 7) {
                hotX = bitmap.getWidth() / 2;
                hotY = bitmap.getHeight() / 2;
            } else if (shapeName == 3) {
                hotX = (int) (bitmap.getWidth() * 0.3f);
                hotY = 0;
            } else {
                hotX = 0;
                hotY = 0;
            }
        }

        return new PlatformCursor(bitmap, hotX, hotY);
    }
}
