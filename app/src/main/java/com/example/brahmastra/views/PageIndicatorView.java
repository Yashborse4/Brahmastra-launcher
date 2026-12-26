package com.example.brahmastra.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.color.MaterialColors;

/**
 * Compact Material 3 pill/dot page indicator for the multi-page Home ViewPager2.
 * Automatically hides when only 1 page exists and smoothly morphs the active dot
 * into an elongated pill during horizontal swipes.
 */
public class PageIndicatorView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rectF = new RectF();

    private int pageCount = 1;
    private int currentPage = 0;
    private float pageOffset = 0f;

    private float dotDiameterPx;
    private float activePillWidthPx;
    private float dotSpacingPx;

    @ColorInt
    private int activeColor = Color.WHITE;
    @ColorInt
    private int inactiveColor = Color.argb(102, 255, 255, 255); // 40% white

    private ViewPager2 attachedPager;
    private ViewPager2.OnPageChangeCallback pageChangeCallback;
    private RecyclerView.AdapterDataObserver adapterObserver;
    private RecyclerView.Adapter<?> observedAdapter;

    public PageIndicatorView(Context context) {
        super(context);
        init(context);
    }

    public PageIndicatorView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public PageIndicatorView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        dotDiameterPx = 6f * density;
        activePillWidthPx = 18f * density;
        dotSpacingPx = 8f * density;

        int colorPrimary = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorPrimary, Color.WHITE);
        activeColor = colorPrimary;
        inactiveColor = Color.argb(102, 255, 255, 255);
        setVisibility(GONE);
    }

    public void setPageCount(int count) {
        int safeCount = Math.max(0, count);
        if (this.pageCount != safeCount) {
            this.pageCount = safeCount;
            if (currentPage >= safeCount) {
                currentPage = Math.max(0, safeCount - 1);
                pageOffset = 0f;
            }
            setVisibility(safeCount > 1 ? VISIBLE : GONE);
            requestLayout();
            invalidate();
        }
    }

    public void setCurrentPage(int page) {
        if (pageCount <= 0) {
            return;
        }
        int clamped = Math.max(0, Math.min(page, pageCount - 1));
        this.currentPage = clamped;
        this.pageOffset = 0f;
        invalidate();
    }

    public void setUseLightOnWallpaper(boolean lightText) {
        if (lightText) {
            activeColor = Color.WHITE;
            inactiveColor = Color.argb(102, 255, 255, 255);
        } else {
            activeColor = MaterialColors.getColor(
                    this, com.google.android.material.R.attr.colorPrimary, 0xFF0B57D0);
            inactiveColor = Color.argb(102, 31, 31, 31);
        }
        invalidate();
    }

    public void setIndicatorColors(@ColorInt int activeColor, @ColorInt int inactiveColor) {
        this.activeColor = activeColor;
        this.inactiveColor = inactiveColor;
        invalidate();
    }

    public void attachToViewPager2(@Nullable ViewPager2 viewPager) {
        detachFromViewPager2();
        if (viewPager == null) {
            return;
        }
        this.attachedPager = viewPager;

        pageChangeCallback = new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
                currentPage = position;
                pageOffset = Math.max(0f, Math.min(1f, positionOffset));
                invalidate();
            }

            @Override
            public void onPageSelected(int position) {
                currentPage = position;
                pageOffset = 0f;
                invalidate();
            }
        };
        viewPager.registerOnPageChangeCallback(pageChangeCallback);

        syncFromPagerAdapter(viewPager);
    }

    public void syncFromPagerAdapter(@Nullable ViewPager2 viewPager) {
        if (viewPager == null) {
            return;
        }
        RecyclerView.Adapter<?> adapter = viewPager.getAdapter();
        if (observedAdapter != adapter) {
            if (observedAdapter != null && adapterObserver != null) {
                try {
                    observedAdapter.unregisterAdapterDataObserver(adapterObserver);
                } catch (IllegalStateException ignored) {
                }
            }
            observedAdapter = adapter;
            if (adapter != null) {
                adapterObserver = new RecyclerView.AdapterDataObserver() {
                    @Override
                    public void onChanged() {
                        setPageCount(adapter.getItemCount());
                    }

                    @Override
                    public void onItemRangeInserted(int positionStart, int itemCount) {
                        setPageCount(adapter.getItemCount());
                    }

                    @Override
                    public void onItemRangeRemoved(int positionStart, int itemCount) {
                        setPageCount(adapter.getItemCount());
                    }
                };
                adapter.registerAdapterDataObserver(adapterObserver);
            }
        }
        if (adapter != null) {
            setPageCount(adapter.getItemCount());
            setCurrentPage(viewPager.getCurrentItem());
        } else {
            setPageCount(0);
        }
    }

    public void detachFromViewPager2() {
        if (attachedPager != null && pageChangeCallback != null) {
            attachedPager.unregisterOnPageChangeCallback(pageChangeCallback);
        }
        if (observedAdapter != null && adapterObserver != null) {
            try {
                observedAdapter.unregisterAdapterDataObserver(adapterObserver);
            } catch (IllegalStateException ignored) {
            }
        }
        attachedPager = null;
        pageChangeCallback = null;
        observedAdapter = null;
        adapterObserver = null;
    }

    @Override
    protected void onDetachedFromWindow() {
        detachFromViewPager2();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredWidth;
        if (pageCount <= 1) {
            desiredWidth = 0;
        } else {
            float totalDotsWidth = (pageCount - 1) * dotDiameterPx + activePillWidthPx;
            float totalSpacing = (pageCount - 1) * dotSpacingPx;
            desiredWidth = Math.round(totalDotsWidth + totalSpacing + getPaddingLeft() + getPaddingRight());
        }
        int desiredHeight = Math.round(dotDiameterPx + getPaddingTop() + getPaddingBottom());

        setMeasuredDimension(
                resolveSize(desiredWidth, widthMeasureSpec),
                resolveSize(desiredHeight, heightMeasureSpec)
        );
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (pageCount <= 1) {
            return;
        }

        float totalWidth = (pageCount - 1) * dotDiameterPx + activePillWidthPx + (pageCount - 1) * dotSpacingPx;
        float startX = getPaddingLeft() + Math.max(0f, (getWidth() - getPaddingLeft() - getPaddingRight() - totalWidth) / 2f);
        float centerY = getPaddingTop() + (getHeight() - getPaddingTop() - getPaddingBottom()) / 2f;
        float radius = dotDiameterPx / 2f;

        float x = startX;
        for (int i = 0; i < pageCount; i++) {
            float weight = 0f;
            if (i == currentPage) {
                weight = 1f - pageOffset;
            } else if (i == currentPage + 1) {
                weight = pageOffset;
            }

            float width = dotDiameterPx + (activePillWidthPx - dotDiameterPx) * weight;
            paint.setColor(blendColors(inactiveColor, activeColor, weight));
            rectF.set(x, centerY - radius, x + width, centerY + radius);
            canvas.drawRoundRect(rectF, radius, radius, paint);
            x += width + dotSpacingPx;
        }
    }

    private static int blendColors(@ColorInt int from, @ColorInt int to, float ratio) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        float inv = 1f - clamped;
        int a = Math.round(Color.alpha(from) * inv + Color.alpha(to) * clamped);
        int r = Math.round(Color.red(from) * inv + Color.red(to) * clamped);
        int g = Math.round(Color.green(from) * inv + Color.green(to) * clamped);
        int b = Math.round(Color.blue(from) * inv + Color.blue(to) * clamped);
        return Color.argb(a, r, g, b);
    }
}
