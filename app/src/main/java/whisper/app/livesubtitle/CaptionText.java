package whisper.app.livesubtitle;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.widget.TextView;

public final class CaptionText extends TextView {
    private boolean outline;

    public CaptionText(Context context, AttributeSet attrs) { super(context, attrs); }

    void style(boolean stroke, boolean shadow) {
        outline = stroke;
        float d = getResources().getDisplayMetrics().density;
        setShadowLayer(shadow ? 2 * d : 0, 0, d, Color.BLACK);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (outline && getLayout() != null) {
            TextPaint paint = getPaint();
            TextPaint backup = new TextPaint();
            backup.set(paint);
            int save = canvas.save();
            canvas.translate(getCompoundPaddingLeft(), getExtendedPaddingTop());
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(getTextSize() * 0.115f);
            paint.setColor(Color.BLACK);
            getLayout().draw(canvas);
            paint.set(backup);
            canvas.restoreToCount(save);
        }
        super.onDraw(canvas);
    }
}
