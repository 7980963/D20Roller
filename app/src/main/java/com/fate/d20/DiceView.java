package com.fate.d20;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Resolution-independent D20 illustration with geometric facets and a soft copper glow. */
final class DiceView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Typeface faceFont = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Shader facets = new LinearGradient(-.8f, -1, .7f, 1,
            new int[]{0xff6d4934, 0xff382a23, 0xff211e1b}, null, Shader.TileMode.CLAMP);
    private Shader glow;
    private static final float[] OUTLINE = {0,-1, .866f,-.5f, .866f,.5f, 0,1, -.866f,.5f, -.866f,-.5f};
    private static final float[] TOP_LEFT = {0,-1, 0,-.53f, -.866f,-.5f};
    private static final float[] TOP_RIGHT = {0,-1, .866f,-.5f, 0,-.53f};
    private static final float[] LEFT = {-.866f,-.5f, -.56f,.43f, -.866f,.5f};
    private static final float[] RIGHT = {.866f,-.5f, .866f,.5f, .56f,.43f};
    private static final float[] FACE = {0,-.53f, -.56f,.43f, .56f,.43f};
    private String face = "20";
    private float tumble;
    private boolean rolling;

    DiceView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void show(String value, float progress, boolean inMotion) {
        face = value;
        tumble = progress;
        rolling = inMotion;
        invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width > 0 && height > 0) glow = new RadialGradient(0, 0, Math.min(width, height) * .49f,
                new int[]{0x304b3023, 0x18573c29, Color.TRANSPARENT}, null, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        float radius = size * .32f;
        canvas.save();
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(glow);
        canvas.drawCircle(0, 0, size * .49f, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xff333332);
        paint.setStrokeWidth(size / 300f);
        canvas.drawCircle(0, 0, radius * 1.37f, paint);
        canvas.drawCircle(0, 0, radius * 1.48f, paint);
        for (int i = 0; i < 12; i++) {
            canvas.save();
            canvas.rotate(i * 30);
            canvas.drawLine(0, -radius * 1.42f, 0, -radius * (i % 3 == 0 ? 1.52f : 1.46f), paint);
            canvas.restore();
        }
        if (rolling) {
            canvas.rotate((float) Math.sin(tumble * Math.PI * 5) * 20 * (1 - tumble));
            float scale = 1 + .07f * (float) Math.sin(tumble * Math.PI * 8);
            canvas.scale(scale, scale);
        }
        canvas.scale(radius, radius);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(facets);
        polygon(canvas, OUTLINE);
        paint.setShader(null);
        paint.setColor(0xff65442f);
        polygon(canvas, TOP_LEFT);
        paint.setColor(0xff493124);
        polygon(canvas, TOP_RIGHT);
        paint.setColor(0xff2b241f);
        polygon(canvas, LEFT);
        paint.setColor(0xff30261f);
        polygon(canvas, RIGHT);
        paint.setColor(0xff493425);
        polygon(canvas, FACE);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.015f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(0xffd5a071);
        polygon(canvas, OUTLINE);
        polygon(canvas, FACE);
        line(canvas, 0,-1, 0,-.53f);
        line(canvas, -.866f,-.5f, 0,-.53f);
        line(canvas, .866f,-.5f, 0,-.53f);
        line(canvas, -.866f,-.5f, -.56f,.43f);
        line(canvas, .866f,-.5f, .56f,.43f);
        line(canvas, -.866f,.5f, -.56f,.43f);
        line(canvas, .866f,.5f, .56f,.43f);
        line(canvas, 0,1, -.56f,.43f);
        line(canvas, 0,1, .56f,.43f);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(faceFont);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(.49f);
        paint.setColor(0xffffe2bb);
        canvas.drawText(face, 0, .23f, paint);
        paint.setTextSize(.145f);
        paint.setColor(0xffb98d65);
        canvas.save();
        canvas.rotate(-32);
        canvas.drawText("8", -.45f, -.39f, paint);
        canvas.restore();
        canvas.save();
        canvas.rotate(32);
        canvas.drawText("14", .45f, -.39f, paint);
        canvas.restore();
        canvas.restore();
    }

    private void polygon(Canvas canvas, float[] coords) {
        path.reset();
        path.moveTo(coords[0], coords[1]);
        for (int i = 2; i < coords.length; i += 2) path.lineTo(coords[i], coords[i + 1]);
        path.close();
        canvas.drawPath(path, paint);
    }

    private void line(Canvas canvas, float x1, float y1, float x2, float y2) {
        canvas.drawLine(x1, y1, x2, y2, paint);
    }
}
