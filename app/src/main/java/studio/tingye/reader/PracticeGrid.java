package studio.tingye.reader;

import android.view.View;
import android.view.ViewGroup;

/** Wraps word tiles at their natural width, or lays out a set of equal-width reference cards. */
final class PracticeGrid extends ViewGroup {
    private final int gap;
    private final int minCell;
    private final boolean equalColumns;

    PracticeGrid(PaperActivity activity, boolean equalColumns) {
        super(activity);
        this.equalColumns = equalColumns;
        gap = activity.dp(8);
        minCell = activity.dp(Math.round(144 * Math.max(1f, getResources().getConfiguration().fontScale)));
    }

    @Override protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        boolean two = equalColumns && available >= 2 * minCell + gap;
        int limit = two ? (available - gap) / 2 : available;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.measure(MeasureSpec.makeMeasureSpec(limit, equalColumns ? MeasureSpec.EXACTLY : MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
        if (two) {
            View first = null;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                if (first == null) { first = child; continue; }
                int height = Math.max(first.getMeasuredHeight(), child.getMeasuredHeight());
                View shorter = first.getMeasuredHeight() < height ? first : child;
                if (shorter.getMeasuredHeight() < height)
                    shorter.measure(MeasureSpec.makeMeasureSpec(limit, MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
                first = null;
            }
        }
        setMeasuredDimension(width, resolveSize(arrange(available, false), heightSpec));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        arrange(r - l - getPaddingLeft() - getPaddingRight(), true);
    }

    private int arrange(int available, boolean layout) {
        int x = 0, y = getPaddingTop(), rowHeight = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            int width = child.getMeasuredWidth(), height = child.getMeasuredHeight();
            if (x > 0 && x + width > available) {
                y += rowHeight + gap;
                x = 0;
                rowHeight = 0;
            }
            if (layout) {
                int left = getPaddingLeft() + x;
                child.layout(left, y, left + width, y + height);
            }
            x += width + gap;
            rowHeight = Math.max(rowHeight, height);
        }
        return y + rowHeight + getPaddingBottom();
    }
}
