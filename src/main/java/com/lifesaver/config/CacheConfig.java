package com.lifesaver.config;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.support.SimpleValueWrapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    public CacheManager cacheManager() {
        return new CacheManager() {
            private final ConcurrentHashMap<String, Cache> caches = new ConcurrentHashMap<>();

            @Override
            public Cache getCache(String name) {
                return caches.computeIfAbsent(name, TtlCache::new);
            }

            @Override
            public Collection<String> getCacheNames() {
                return caches.keySet();
            }
        };
    }

    private static class TtlCache implements Cache {
        private final String name;
        private final ConcurrentHashMap<Object, TtlValue> store = new ConcurrentHashMap<>();
        private static final long TTL_MS = TimeUnit.MINUTES.toMillis(5);

        public TtlCache(String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Object getNativeCache() {
            return store;
        }

        @Override
        public ValueWrapper get(Object key) {
            TtlValue val = store.get(key);
            if (val == null) return null;
            if (System.currentTimeMillis() - val.timestamp > TTL_MS) {
                store.remove(key);
                return null;
            }
            return new SimpleValueWrapper(val.value);
        }

        @Override
        public <T> T get(Object key, Class<T> type) {
            ValueWrapper wrapper = get(key);
            return wrapper != null ? type.cast(wrapper.get()) : null;
        }

        @SuppressWarnings("unchecked")
        @Override
        public <T> T get(Object key, java.util.concurrent.Callable<T> valueLoader) {
            TtlValue val = store.get(key);
            if (val != null && (System.currentTimeMillis() - val.timestamp <= TTL_MS)) {
                return (T) val.value;
            }
            try {
                T loaded = valueLoader.call();
                put(key, loaded);
                return loaded;
            } catch (Exception e) {
                throw new ValueRetrievalException(key, valueLoader, e);
            }
        }

        @Override
        public void put(Object key, Object value) {
            store.put(key, new TtlValue(value, System.currentTimeMillis()));
        }

        @Override
        public void evict(Object key) {
            store.remove(key);
        }

        @Override
        public void clear() {
            store.clear();
        }

        private static class TtlValue {
            final Object value;
            final long timestamp;

            TtlValue(Object value, long timestamp) {
                this.value = value;
                this.timestamp = timestamp;
            }
        }
    }
}
