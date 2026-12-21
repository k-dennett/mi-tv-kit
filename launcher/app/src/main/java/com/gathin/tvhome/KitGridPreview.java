package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** Show the maximum layout without requesting any app icons or changing Home. */
public final class KitGridPreview extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int columns, rows, occupied;

    public KitGridPreview(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void showGrid(KitShelf.Preview grid) {
        if (columns == grid.columns() && rows == 1 + grid.extraRows() && occupied == grid.shown()) return;
        columns = grid.columns();
        rows = 1 + grid.extraRows();
        occupied = grid.shown();
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (columns == 0) return;
        float gap = 4 * getResources().getDisplayMetrics().density;
        float width = Math.min((getWidth() - (columns - 1) * gap) / columns,
                (getHeight() - (rows - 1) * gap) / rows * 16 / 9);
        if (width <= 0) return;
        float height = width * 9 / 16;
        float left = (getWidth() - (width + gap) * columns + gap) / 2;
        float y = (getHeight() - (height + gap) * rows + gap) / 2;
        for (int r = 0; r < rows; r++, y += height + gap) {
            float x = left;
            for (int c = 0; c < columns; c++, x += width + gap) {
                boolean filled = r * columns + c < occupied;
                paint.setColor(!filled ? 0xFF434954 : r == 0 ? 0xFF79BAFF : 0xFFB1BDCF);
                canvas.drawRoundRect(x, y, x + width, y + height, gap, gap, paint);
            }
        }
    }
}
