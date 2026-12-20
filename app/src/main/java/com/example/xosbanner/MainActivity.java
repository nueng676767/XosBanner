package com.example.xosbanner;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;

public class MainActivity extends Activity {

    private static final int REQ_PICK = 100;
    private static final String FILE_NAME = "xos_card_bg.jpg";

    private ImageView preview;
    private TextView status;
    private File processed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        processed = new File(getCacheDir(), FILE_NAME);

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("XOS Banner");
        title.setTextSize(26);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("เปลี่ยนรูปพื้นหลังการ์ด XOS ในหน้า \"โทรศัพท์ของฉัน\"\n\n"
                + "1) เปิดโมดูลนี้ใน LSPosed แล้วเลือกขอบเขตเป็น การตั้งค่า (com.android.settings)\n"
                + "2) เลือกรูป แล้วกด \"ใช้รูปนี้\" (ต้องอนุญาต root)\n"
                + "3) เปิดหน้า \"โทรศัพท์ของฉัน\" ใหม่\n\n"
                + "แนะนำรูปแนวนอนอัตราส่วนประมาณ 16:9 (การ์ดจะครอบตัดรูปให้พอดี)");
        hint.setPadding(0, dp(8), 0, dp(12));
        root.addView(hint);

        preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        preview.setBackgroundColor(0xFFDDDDDD);
        root.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(216)));
        if (processed.exists()) {
            preview.setImageBitmap(BitmapFactory.decodeFile(processed.getAbsolutePath()));
        }

        Button pick = new Button(this);
        pick.setText("เลือกรูป");
        pick.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(Intent.createChooser(i, "เลือกรูป"), REQ_PICK);
        });
        root.addView(pick);

        Button apply = new Button(this);
        apply.setText("ใช้รูปนี้ (root)");
        apply.setOnClickListener(v -> applyImage());
        root.addView(apply);

        Button reset = new Button(this);
        reset.setText("คืนค่าเดิม");
        reset.setOnClickListener(v -> resetImage());
        root.addView(reset);

        status = new TextView(this);
        status.setPadding(0, dp(12), 0, 0);
        root.addView(status);

        setContentView(sv);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        setStatus("กำลังเตรียมรูป...");
        new Thread(() -> {
            try {
                Bitmap b = decode(uri, 1600);
                if (b == null) throw new IOException("อ่านรูปไม่ได้");
                try (FileOutputStream out = new FileOutputStream(processed)) {
                    b.compress(Bitmap.CompressFormat.JPEG, 92, out);
                }
                runOnUiThread(() -> {
                    preview.setImageBitmap(b);
                    setStatus("เลือกรูปแล้ว กด \"ใช้รูปนี้\" ได้เลย");
                });
            } catch (Exception e) {
                runOnUiThread(() -> setStatus("ผิดพลาด: " + e));
            }
        }).start();
    }

    private Bitmap decode(Uri uri, int max) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, o);
        }
        int sample = 1;
        while (o.outWidth / sample > max * 2 || o.outHeight / sample > max * 2) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        Bitmap b;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            b = BitmapFactory.decodeStream(in, null, o2);
        }
        if (b == null) return null;
        int w = b.getWidth(), h = b.getHeight();
        int m = Math.max(w, h);
        if (m > max) {
            float s = (float) max / m;
            b = Bitmap.createScaledBitmap(b, Math.round(w * s), Math.round(h * s), true);
        }
        return b;
    }

    private void applyImage() {
        if (!processed.exists()) {
            Toast.makeText(this, "ยังไม่ได้เลือกรูป", Toast.LENGTH_SHORT).show();
            return;
        }
        final String src = processed.getAbsolutePath();
        // คัดลอกรูปเข้าโฟลเดอร์ข้อมูลของ Settings ทุกผู้ใช้ (รวม space ที่สอง) ด้วย root
        final String cmd =
                "for d in /data/user/*/com.android.settings /data/user_de/*/com.android.settings; do "
                + "[ -d \"$d\" ] || continue; "
                + "o=$(stat -c %u:%g \"$d\"); "
                + "mkdir -p \"$d/files\"; "
                + "cp '" + src + "' \"$d/files/" + FILE_NAME + "\"; "
                + "chown $o \"$d/files\" \"$d/files/" + FILE_NAME + "\"; "
                + "chmod 660 \"$d/files/" + FILE_NAME + "\"; "
                + "restorecon -R \"$d/files\"; "
                + "ls -lZ \"$d/files/" + FILE_NAME + "\"; "
                + "echo copied to $d/files; "
                + "done; "
                + "am force-stop com.android.settings";
        setStatus("กำลังใช้รูป...");
        new Thread(() -> {
            String r = runSu(cmd, "copied to");
            runOnUiThread(() -> setStatus("เสร็จแล้ว เปิดหน้า \"โทรศัพท์ของฉัน\" ใหม่\n\n" + r));
        }).start();
    }

    private void resetImage() {
        final String cmd =
                "rm -f /data/user/*/com.android.settings/files/" + FILE_NAME + " /data/user_de/*/com.android.settings/files/" + FILE_NAME + "; "
                + "echo removed; "
                + "am force-stop com.android.settings";
        setStatus("กำลังคืนค่าเดิม...");
        new Thread(() -> {
            String r = runSu(cmd, "removed");
            runOnUiThread(() -> setStatus("คืนค่าเดิมแล้ว\n\n" + r));
        }).start();
    }

    /**
     * su ที่สืบทอด mount namespace ของแอป จะมองไม่เห็น /data/user/0/<แอปอื่น>
     * จึงลองรันใน global mount namespace ก่อน (-M / -mm) แล้วค่อยถอยไป su ธรรมดา
     */
    private String runSu(String cmd, String marker) {
        String[][] variants = {
                {"su", "-M", "-c"},
                {"su", "-mm", "-c"},
                {"su", "-c"}
        };
        String last = "";
        for (String[] v : variants) {
            String r = exec(v, cmd);
            last = "[" + String.join(" ", v) + "] " + r;
            if (r.contains(marker)) return last;
        }
        return last;
    }

    private String exec(String[] prefix, String cmd) {
        try {
            String[] full = new String[prefix.length + 1];
            System.arraycopy(prefix, 0, full, 0, prefix.length);
            full[prefix.length] = cmd;
            Process p = new ProcessBuilder(full).redirectErrorStream(true).start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line).append('\n');
            }
            int code = p.waitFor();
            return "exit=" + code + "\n" + sb;
        } catch (Exception e) {
            return "ผิดพลาด (ไม่มี root?): " + e;
        }
    }

    private void setStatus(String s) {
        status.setText(s);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
