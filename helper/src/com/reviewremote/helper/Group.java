package com.reviewremote.helper;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/** Rows that belong together. The outer corners of the whole group are round, those between rows nearly square. */
final class Group extends LinearLayout {
    Group(Context c) {
        super(c);
        setOrientation(VERTICAL);
    }

    void add(Row row) {
        LayoutParams p = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        addView(row, p);
        shape();
    }

    /** Gives each row its corners and gap. Call it after showing or hiding one. */
    void shape() {
        float dp = getResources().getDisplayMetrics().density;
        Row last = null;
        for (int i = 0; i < getChildCount(); i++) if (getChildAt(i).getVisibility() != View.GONE) last = (Row) getChildAt(i);
        boolean first = true;
        for (int i = 0; i < getChildCount(); i++) {
            Row row = (Row) getChildAt(i);
            if (row.getVisibility() == View.GONE) continue;
            float top = first || row.chosen ? 16 * dp : 4 * dp, bottom = row == last || row.chosen ? 16 * dp : 4 * dp;
            row.back.corners(top, top, bottom, bottom, 16 * dp);
            ((LayoutParams) row.getLayoutParams()).topMargin = first ? 0 : Math.round(2 * dp);
            first = false;
        }
        requestLayout();
    }
}
