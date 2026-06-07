package com.example.musicplayerapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

public class SpectrumView extends View {

    private static final int NUM_BARS = 64;
    private static final float SMOOTH_DOWN = 0.5f; // інерція падіння стовпців

    private final float[] smoothed = new float[NUM_BARS];
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public SpectrumView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    /**
     * Викликається з PlayerActivity щоразу як Visualizer повертає FFT-дані.
     * fft[] — масив байтів: пари [re, im] для кожного частотного біну.
     */
    public void updateFft(byte[] fft) {
        int usable = fft.length / 2;

        // Коефіцієнти підсилення для кожної зони (баси → голос → високі)
        // Чим більше число — тим більше підсилюється та зона
        float[] zoneGain = {
                0.3f,  // баси (0–25%) — послаблюємо
                0.8f,  // низькі середні (25–50%)
                1.4f,  // середні, голос (50–75%) — підсилюємо
                2.0f   // високі (75–100%) — підсилюємо найбільше
        };

        for (int i = 0; i < NUM_BARS; i++) {
            float posLog = (float)(Math.pow(usable, (float) i / NUM_BARS));
            int idx = Math.min((int) posLog, usable - 1);
            idx = (idx % 2 == 0) ? idx : idx - 1;

            // Усереднення сусідніх бінів
            float sum = 0;
            int count = 0;
            for (int k = idx; k < Math.min(idx + 4, fft.length - 1); k += 2) {
                float re = fft[k];
                float im = fft[k + 1];
                sum += (float) Math.sqrt(re * re + im * im);
                count++;
            }
            float magnitude = (sum / count) / 128f;

            // Визначаємо зону і застосовуємо коефіцієнт
            int zone = Math.min((int)((float) i / NUM_BARS * 4), 3);
            magnitude = Math.min(magnitude * zoneGain[zone], 1.0f);

            if (magnitude > smoothed[i]) {
                smoothed[i] = magnitude;
            } else {
                smoothed[i] = smoothed[i] * SMOOTH_DOWN + magnitude * (1 - SMOOTH_DOWN);
            }
        }

        postInvalidate();
    }

    /** Скидає всі стовпці до нуля (при паузі або зміні треку). */
    public void clear() {
        for (int i = 0; i < NUM_BARS; i++) smoothed[i] = 0f;
        postInvalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();

        float totalBarW = (float) w / NUM_BARS;
        float barW = totalBarW * 0.65f;
        float gap  = totalBarW * 0.35f;

        for (int i = 0; i < NUM_BARS; i++) {
            // Логарифмічна висота — природна для слуху
            float logH = (float) (Math.log1p(smoothed[i] * 9) / Math.log(10));
            float barH = Math.max(4f, logH * h * 0.95f);

            float left = i * totalBarW + gap / 2f;
            float top  = h - barH;

            // Колір: фіолетовий (низькі частоти) → блакитний (високі)
            float t = (float) i / NUM_BARS;
            barPaint.setColor(Color.WHITE);

            rect.set(left, top, left + barW, h);
            canvas.drawRoundRect(rect, 5f, 5f, barPaint);
        }
    }
}
