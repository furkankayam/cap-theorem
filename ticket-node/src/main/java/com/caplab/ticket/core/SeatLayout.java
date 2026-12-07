package com.caplab.ticket.core;

import java.util.ArrayList;
import java.util.List;

/** Salon düzeni: A1..A10, B1..B10, ... */
public final class SeatLayout {

    private SeatLayout() {}

    public static List<String> ids(int rows, int cols) {
        List<String> ids = new ArrayList<>(rows * cols);
        for (int r = 0; r < rows; r++) {
            char row = (char) ('A' + r);
            for (int c = 1; c <= cols; c++) {
                ids.add(row + String.valueOf(c));
            }
        }
        return ids;
    }
}
