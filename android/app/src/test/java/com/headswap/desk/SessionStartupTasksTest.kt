package com.headswap.desk

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class SessionStartupTasksTest {
    @Test fun closedBeforeInstallationDoesNotRegisterTasks() {
        val closed = AtomicBoolean(true)
        val tasks = SessionStartupTasks(closed::get)
        tasks.install { fail("Closed session must not install tasks") }
        var retired = false
        tasks.retire { retired = true }
        assertTrue(retired)
    }

    @Test fun closeDuringInstallationRetiresAfterInstallationCompletes() {
        val closed = AtomicBoolean(false)
        val tasks = SessionStartupTasks(closed::get)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val closeStarted = CountDownLatch(1)
        val installed = AtomicBoolean(false)
        val retired = AtomicBoolean(false)
        val workers = Executors.newFixedThreadPool(2)
        try {
            val start = workers.submit {
                tasks.install {
                    entered.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    check(!retired.get())
                    installed.set(true)
                }
            }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            val close = workers.submit {
                closed.set(true)
                closeStarted.countDown()
                tasks.retire {
                    check(installed.get())
                    retired.set(true)
                }
            }
            assertTrue(closeStarted.await(5, TimeUnit.SECONDS))
            release.countDown()
            start.get(5, TimeUnit.SECONDS)
            close.get(5, TimeUnit.SECONDS)
            assertTrue(retired.get())
            tasks.install { fail("Retired session must not reinstall tasks") }
        } finally {
            release.countDown()
            workers.shutdownNow()
        }
    }

    @Test fun normalStartAndStopInstallAndRetireExactlyOncePerInvocation() {
        val closed = AtomicBoolean(false)
        val tasks = SessionStartupTasks(closed::get)
        val order = mutableListOf<String>()
        tasks.install { order.add("install") }
        closed.set(true)
        tasks.retire { order.add("retire") }
        tasks.install { fail("Closed session must not install again") }
        assertEquals(listOf("install", "retire"), order)
    }
}
