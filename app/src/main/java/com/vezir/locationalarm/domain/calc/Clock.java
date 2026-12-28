package com.vezir.locationalarm.domain.calc;

/**
 * Deterministik test edilebilirlik icin saat soyutlamasi.
 */
public interface Clock {
    long wallTimeMs();
    long elapsedMs();
    long elapsedNanos();
}
