// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import org.jetbrains.annotations.Nullable;
import java.util.Optional;
public class TrueFalseAndCustomResult<T> {
    private static final TrueFalseAndCustomResult<?> TRUE = new TrueFalseAndCustomResult<>(null, 0);
    private static final TrueFalseAndCustomResult<?> FALSE = new TrueFalseAndCustomResult<>(null, 1);
    private static final TrueFalseAndCustomResult<?> PASS = new TrueFalseAndCustomResult<>(null, 2);
    @Nullable
    private final T text;
    public final int flag;
    private TrueFalseAndCustomResult(T text, int flag) {
        this.text = text;
        this.flag = flag;
    }
    @SuppressWarnings("unchecked")
    public static <T> TrueFalseAndCustomResult<T> yes() { return (TrueFalseAndCustomResult<T>) TRUE; }
    @SuppressWarnings("unchecked")
    public static <T> TrueFalseAndCustomResult<T> allow() { return (TrueFalseAndCustomResult<T>) TRUE; }
    @SuppressWarnings("unchecked")
    public static <T> TrueFalseAndCustomResult<T> no() { return (TrueFalseAndCustomResult<T>) FALSE; }
    @SuppressWarnings("unchecked")
    public static <T> TrueFalseAndCustomResult<T> disallow() { return (TrueFalseAndCustomResult<T>) FALSE; }
    @SuppressWarnings("unchecked")
    public static <T> TrueFalseAndCustomResult<T> pass() { return (TrueFalseAndCustomResult<T>) PASS; }
    public static <T> TrueFalseAndCustomResult<T> custom(T text) { return new TrueFalseAndCustomResult<>(text, 3); }
    public Optional<T> getContent() { return Optional.ofNullable(text); }
    public boolean isTrue() { return this.flag == 0; }
    public boolean isFalse() { return this.flag == 1; }
    public boolean isPass() { return this.flag == 2; }
    public boolean isCustom() { return this.flag == 3; }
}
