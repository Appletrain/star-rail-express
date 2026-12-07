// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.utils;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.ZoneId;
public class LocalDateData implements Serializable {
    private static final long serialVersionUID = 1L;
    private int day;
    private int month;
    private int year;
    public LocalDateData() {
        LocalDate today = LocalDate.now();
        this.day = today.getDayOfMonth();
        this.month = today.getMonthValue();
        this.year = today.getYear();
    }
    public LocalDateData(ZoneId zoneId) {
        LocalDate today = LocalDate.now(zoneId);
        this.day = today.getDayOfMonth();
        this.month = today.getMonthValue();
        this.year = today.getYear();
    }
    public LocalDateData(String timezone) {
        LocalDate today = LocalDate.now(ZoneId.of(timezone));
        this.day = today.getDayOfMonth();
        this.month = today.getMonthValue();
        this.year = today.getYear();
    }
    public int getDay() { return day; }
    public int getMonth() { return month; }
    public int getYear() { return year; }
}
