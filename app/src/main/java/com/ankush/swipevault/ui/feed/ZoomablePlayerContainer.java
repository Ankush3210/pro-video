package com.ankush.swipevault.ui.feed;

import android.content.Context;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewParent;
import android.widget.FrameLayout;

/**
 * MX-Style Gesture & Zoom Container:
 * - Pinch-to-Zoom (1.0x - 5.0x) & Two-Finger/Zoomed Pan
 * - Single Tap: Play / Pause + Wake Eco HUD
 * - Double Tap Left/Right: -10s / +10s Seek
 * - Press & Hold: Temporary 2.0x Speed Boost
 * - Left Edge Vertical Drag: Brightness | Right Edge Vertical Drag: Volume (up to 200%)
 */
public class ZoomablePlayerContainer extends FrameLayout {

    public interface GestureCallbacks {
        void onSingleTap();
        void onDoubleTapSeek(int deltaMs);
        void onHoldSpeedStart();
        void onHoldSpeedEnd();
        void onVerticalBrightnessDrag(float deltaFraction);
        void onVerticalVolumeDrag(float deltaFraction);
    }

    private GestureCallbacks callbacks;
    private ScaleGestureDetector scaleDetector;
    private GestureDetector gestureDetector;

    private float currentScale = 1.0f;
    private float transX = 0f;
    private float transY = 0f;
    private float lastX = 0f;
    private float lastY = 0f;
    private float startX = 0f;
    private float startY = 0f;
    private boolean isHoldingSpeed = false;
    private boolean isVerticalEdgeDrag = false;
    private boolean isLeftEdge = false;

    public ZoomablePlayerContainer(Context context) {
        super(context);
        init(context);
    }

    public ZoomablePlayerContainer(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                currentScale = Math.max(1.0f, Math.min(5.0f, currentScale * detector.getScaleFactor()));
                if (currentScale <= 1.02f) {
                    currentScale = 1.0f;
                    transX = 0f;
                    transY = 0f;
                }
                applyTransform();
                return true;
            }
        });

        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (callbacks != null) callbacks.onSingleTap();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (callbacks != null) {
                    boolean rightSide = e.getX() > getWidth() * 0.5f;
                    callbacks.onDoubleTapSeek(rightSide ? 10000 : -10000);
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (!isVerticalEdgeDrag && currentScale <= 1.05f && callbacks != null) {
                    isHoldingSpeed = true;
                    callbacks.onHoldSpeedStart();
                }
            }
        });
    }

    public void setGestureCallbacks(GestureCallbacks callbacks) {
        this.callbacks = callbacks;
    }

    public void resetZoom() {
        currentScale = 1.0f;
        transX = 0f;
        transY = 0f;
        applyTransform();
    }

    private void applyTransform() {
        if (getChildCount() == 0) return;
        View target = getChildAt(0);
        target.setScaleX(currentScale);
        target.setScaleY(currentScale);
        target.setTranslationX(transX);
        target.setTranslationY(transY);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);

        ViewParent parent = getParent();
        if (parent != null && (currentScale > 1.05f || scaleDetector.isInProgress())) {
            parent.requestDisallowInterceptTouchEvent(true);
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = event.getX();
                startY = event.getY();
                lastX = startX;
                lastY = startY;
                isVerticalEdgeDrag = false;
                isLeftEdge = startX < getWidth() * 0.35f;
                break;

            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() == 1 && !scaleDetector.isInProgress() && !isHoldingSpeed) {
                    float dx = event.getX() - lastX;
                    float dy = event.getY() - lastY;
                    float totalDx = Math.abs(event.getX() - startX);
                    float totalDy = Math.abs(event.getY() - startY);

                    if (currentScale > 1.05f) {
                        transX += dx;
                        transY += dy;
                        applyTransform();
                    } else if (!isVerticalEdgeDrag && totalDy > 36f && totalDy > totalDx * 1.6f) {
                        // Capture left/right edge vertical drag for brightness/volume
                        if (startX < getWidth() * 0.32f || startX > getWidth() * 0.68f) {
                            isVerticalEdgeDrag = true;
                            if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                        }
                    }

                    if (isVerticalEdgeDrag && callbacks != null) {
                        float deltaFrac = -dy / Math.max(1f, getHeight() * 0.7f);
                        if (isLeftEdge) callbacks.onVerticalBrightnessDrag(deltaFrac);
                        else callbacks.onVerticalVolumeDrag(deltaFrac);
                    }
                }
                lastX = event.getX();
                lastY = event.getY();
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (isHoldingSpeed && callbacks != null) {
                    isHoldingSpeed = false;
                    callbacks.onHoldSpeedEnd();
                }
                isVerticalEdgeDrag = false;
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                break;
        }
        return true;
    }
}
