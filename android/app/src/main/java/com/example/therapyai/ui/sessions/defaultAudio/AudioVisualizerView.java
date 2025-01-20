package com.example.therapyai.ui.sessions.defaultAudio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;

import com.example.therapyai.R;

import java.util.ArrayList;
import java.util.List;

public class AudioVisualizerView extends View {
    private static final int MAX_AMPLITUDES = 100;
    private List<Float> amplitudes;
    private Paint paint;
    private Path path;

    public AudioVisualizerView(Context context) {
        super(context);
        init();
    }

    public AudioVisualizerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        amplitudes = new ArrayList<>();
        paint = new Paint();
        paint.setColor(ContextCompat.getColor(getContext(), R.color.primary_dark));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setAntiAlias(true);
        path = new Path();
    }

    public void addAmplitude(float amplitude) {
        float scaledAmplitude = amplitude / 32767.0f; // Normalize amplitude
        amplitudes.add(scaledAmplitude);

        if (amplitudes.size() > MAX_AMPLITUDES) {
            amplitudes.remove(0);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (amplitudes.isEmpty()) return;

        float width = getWidth();
        float height = getHeight();
        float midHeight = height / 2;
        float xStep = width / MAX_AMPLITUDES;

        path.reset();
        path.moveTo(0, midHeight);

        for (int i = 0; i < amplitudes.size(); i++) {
            float x = i * xStep;
            float amplitude = amplitudes.get(i) * midHeight;
            path.lineTo(x, midHeight + amplitude);
        }

        for (int i = amplitudes.size() - 1; i >= 0; i--) {
            float x = i * xStep;
            float amplitude = amplitudes.get(i) * midHeight;
            path.lineTo(x, midHeight - amplitude);
        }

        path.close();
        canvas.drawPath(path, paint);
    }
}