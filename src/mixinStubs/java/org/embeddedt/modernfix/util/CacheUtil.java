package org.embeddedt.modernfix.util;

import com.google.common.cache.LoadingCache;
import java.util.function.Function;

public class CacheUtil {
    public static <K, V> LoadingCache<K, V> simpleCacheForLambda(Function<K, V> function, long maxSize) {
        return null;
    }
}
