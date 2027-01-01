package com.pcptoolkit.sandbox.reflection;

import com.pcptoolkit.sandbox.reflection.annotation.*;
import org.junit.Test;
import java.util.concurrent.*;
import static org.junit.Assert.*;

public class SandboxReflectionCacheTest {
    public static class First {
        private int number = 3;
        private String describe(int n) { return "first:" + n; }
        private String describe(String n) { return "text:" + n; }
    }
    public static class Second {
        private int number = 7;
        private String describe(int n) { return "second:" + n; }
        private String describe(String n) { return "secondText:" + n; }
    }
    public interface Common {
        @MirrorField int number();
        @MirrorFieldSetNotProcess void _set_number(int n);
        String describe(int n);
        String describe(String n);
        Object absent();
    }
    @MirrorClass(First.class) public interface FirstMirror extends Common {}
    @MirrorClass(Second.class) public interface SecondMirror extends Common {}

    @Test public void cacheSeparatesTargetClassesAndOverloads() {
        First first = new First();
        First another = new First();
        Second second = new Second();
        Common a = SandboxReflection.create(FirstMirror.class, first, true);
        Common b = SandboxReflection.create(SecondMirror.class, second, true);
        Common c = SandboxReflection.create(FirstMirror.class, another, true);
        a._set_number(19);
        assertEquals(19, a.number());
        assertEquals(3, c.number());
        assertEquals(7, b.number());
        assertEquals("first:4", a.describe(4));
        assertEquals("text:4", a.describe("4"));
        assertEquals("second:4", b.describe(4));
    }

    @Test public void concurrentResolutionDoesNotMixCallers() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            java.util.List<Future<?>> jobs = new java.util.ArrayList<>();
            for (int i = 0; i < 100; i++) {
                final int n = i;
                jobs.add(pool.submit(() -> {
                    First first = new First();
                    Common mirror = SandboxReflection.create(FirstMirror.class, first, true);
                    mirror._set_number(n);
                    assertEquals(n, mirror.number());
                    assertEquals("first:" + n, mirror.describe(n));
                }));
            }
            for (Future<?> job : jobs) job.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test public void quietAndThrowingProxiesRemainDistinct() {
        First first = new First();
        Common quiet = SandboxReflection.create(FirstMirror.class, first, false);
        Common strict = SandboxReflection.create(FirstMirror.class, first, true);
        assertNull(quiet.absent());
        assertThrows(Exception.class, strict::absent);
    }
}
