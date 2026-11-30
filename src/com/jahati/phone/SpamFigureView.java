package com.jahati.phone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * A hooded silhouette drawn from scratch for the unsaved-number screen: dark hood,
 * a shadowed face and two narrow lit eyes. Nothing here is copied from anywhere.
 */
public class SpamFigureView extends View {

    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hood = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint face = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint eye = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hoodPath = new Path();
    private final RectF tmp = new RectF();

    public SpamFigureView(Context c) {
        this(c, null);
    }

    public SpamFigureView(Context c, AttributeSet a) {
        super(c, a);
        body.setColor(0xFF141416);
        hood.setColor(0xFF1C1C1F);
        face.setColor(0xFF0B0B0C);
        eye.setColor(0xFFFFFFFF);
        glow.setColor(0x33FFFFFF);
        rim.setColor(0xFF3A3A42);
        rim.setStyle(Paint.Style.STROKE);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;

        // shoulders
        tmp.set(cx - w * 0.36f, h * 0.80f, cx + w * 0.36f, h * 1.08f);
        canvas.drawRoundRect(tmp, w * 0.16f, w * 0.16f, body);

        // hood: a tall dome over the head, wider at the shoulders
        hoodPath.reset();
        hoodPath.moveTo(cx - w * 0.255f, h * 0.96f);
        hoodPath.cubicTo(cx - w * 0.285f, h * 0.34f, cx - w * 0.185f, h * 0.05f,
                cx, h * 0.05f);
        hoodPath.cubicTo(cx + w * 0.185f, h * 0.05f, cx + w * 0.285f, h * 0.34f,
                cx + w * 0.255f, h * 0.96f);
        hoodPath.close();
        hood.setShader(new LinearGradient(0, 0, 0, h, 0xFF2A2A2E, 0xFF121214, Shader.TileMode.CLAMP));
        canvas.drawPath(hoodPath, hood);

        // the shadowed opening of the hood
        tmp.set(cx - w * 0.175f, h * 0.26f, cx + w * 0.175f, h * 0.70f);
        canvas.drawOval(tmp, face);
        rim.setStrokeWidth(Math.max(2f, w * 0.010f));
        canvas.drawOval(tmp, rim);

        // two narrow eyes
        float ey = h * 0.44f;
        float ew = w * 0.070f;
        float eh = h * 0.016f;
        tmp.set(cx - w * 0.115f, ey - eh, cx - w * 0.115f + ew, ey + eh);
        canvas.drawRoundRect(tmp, eh, eh, glow);
        canvas.drawRoundRect(tmp, eh, eh, eye);
        tmp.set(cx + w * 0.045f, ey - eh, cx + w * 0.045f + ew, ey + eh);
        canvas.drawRoundRect(tmp, eh, eh, glow);
        canvas.drawRoundRect(tmp, eh, eh, eye);
    }
}
