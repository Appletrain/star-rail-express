// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
public enum TrueFalseResult {
    TRUE, FALSE, PASS;
    public boolean isPass() { return this == PASS; }
    public boolean isTrue() { return this == TRUE; }
    public boolean isFalse() { return this == FALSE; }
}
