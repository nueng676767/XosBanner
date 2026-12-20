package com.example.xosbanner;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;

import java.io.File;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Hook ใน com.android.settings:
 * ImageView ที่ id = os_version_bg (พื้นหลังการ์ด XOS ในหน้า "โทรศัพท์ของฉัน")
 * ถ้ามีไฟล์ files/xos_card_bg.jpg ในข้อมูลของ Settings ให้ใช้รูปนั้นแทน
 */
public class HookEntry implements IXposedHookLoadPackage {

    private static final String TAG = "XosBanner";
    private static final String TARGET = "com.android.settings";
    private static final String BG_ID_NAME = "os_version_bg";
    private static final String FILE_NAME = "xos_card_bg.jpg";

    private static int bgId = -1;
    private static Bitmap cached;
    private static long cachedStamp = -1;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (!TARGET.equals(lpparam.packageName)) return;
        XposedBridge.log("XosBanner: hooking " + lpparam.packageName);

        // ตอน inflate layout ImageView จะเรียก setImageDrawable ตอนสร้าง (id ถูกตั้งไว้แล้ว)
        XposedHelpers.findAndHookMethod(ImageView.class, "setImageDrawable", Drawable.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            if (param.args[0] == null) return;
                            ImageView iv = (ImageView) param.thisObject;
                            if (!isBanner(iv)) return;
                            Drawable d = custom(iv);
                            if (d != null) param.args[0] = d;
                        } catch (Throwable t) {
                            XposedBridge.log(t);
                        }
                    }
                });

        // เผื่อโค้ดของ Settings ตั้งรูปทับด้วย setImageResource ภายหลัง
        XposedHelpers.findAndHookMethod(ImageView.class, "setImageResource", int.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            ImageView iv = (ImageView) param.thisObject;
                            if (!isBanner(iv)) return;
                            Drawable d = custom(iv);
                            if (d != null) iv.setImageDrawable(d);
                        } catch (Throwable t) {
                            XposedBridge.log(t);
                        }
                    }
                });

        // ตอน view ถูกใส่เข้าหน้าจอ ตั้งรูปซ้ำอีกรอบ (กันกรณีโค้ดของ Settings ตั้งรูปทับภายหลัง)
        XposedHelpers.findAndHookMethod(ImageView.class, "onAttachedToWindow",
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            ImageView iv = (ImageView) param.thisObject;
                            if (!isBanner(iv)) return;
                            Drawable d = custom(iv);
                            Log.i(TAG, "attach: banner view found, custom image = " + (d != null));
                            if (d != null) iv.setImageDrawable(d);
                        } catch (Throwable t) {
                            XposedBridge.log(t);
                        }
                    }
                });
        Log.i(TAG, "hooks installed in " + lpparam.packageName);
    }

    private static boolean isBanner(ImageView iv) {
        int id = iv.getId();
        if (id == View.NO_ID) return false;
        if (bgId == -1) {
            bgId = iv.getResources().getIdentifier(BG_ID_NAME, "id", TARGET);
            Log.i(TAG, "resolved id " + BG_ID_NAME + " = " + bgId);
        }
        return bgId != 0 && id == bgId;
    }

    private static synchronized Drawable custom(ImageView iv) {
        File f = new File(iv.getContext().getFilesDir(), FILE_NAME);
        if (!f.exists()) {
            Log.w(TAG, "image file missing: " + f.getAbsolutePath());
            return null;
        }
        long stamp = f.lastModified() ^ f.length();
        if (cached == null || stamp != cachedStamp) {
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (b == null) {
                Log.w(TAG, "cannot decode (unreadable or bad image): " + f.getAbsolutePath());
                return null;
            }
            cached = b;
            cachedStamp = stamp;
        }
        return new BitmapDrawable(iv.getResources(), cached);
    }
}
