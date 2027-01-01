package com.example.data.speech.model

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModelFileOperationsTest {

    @Test
    fun `cancellation while commit is pending prevents install and removes partial`() {
        val operations = ModelFileOperations()
        operations.beginDownload()
        val partFile = File.createTempFile("whisper-commit", ".part")
        val finalFile = File(partFile.parentFile, "${partFile.name}.bin")
        partFile.writeText("verified model")
        val installCheckStarted = CountDownLatch(1)
        val continueInstallCheck = CountDownLatch(1)
        val installed = AtomicBoolean(false)
        val executor = Executors.newSingleThreadExecutor()

        try {
            val install = executor.submit<Boolean> {
                operations.install(
                    partFile = partFile,
                    finalFile = finalFile,
                    checkActive = {
                        installCheckStarted.countDown()
                        if (!continueInstallCheck.await(5, TimeUnit.SECONDS)) {
                            throw AssertionError("Timed out waiting to continue the install check.")
                        }
                    },
                    checkCancelled = {},
                    onInstalled = { installed.set(true) }
                )
            }

            assertTrue(installCheckStarted.await(5, TimeUnit.SECONDS))
            operations.requestCancellation()
            continueInstallCheck.countDown()

            try {
                install.get(5, TimeUnit.SECONDS)
                throw AssertionError("The cancelled install should not complete.")
            } catch (e: ExecutionException) {
                assertTrue(e.cause is CancellationException)
            }

            operations.cancelAndDelete(partFile, finalFile, deleteFinalFile = true)
            assertFalse(installed.get())
            assertFalse(partFile.exists())
            assertFalse(finalFile.exists())
        } finally {
            continueInstallCheck.countDown()
            executor.shutdownNow()
            partFile.delete()
            finalFile.delete()
        }
    }

    @Test
    fun `cancellation racing atomic commit leaves no installed model`() {
        val executor = Executors.newFixedThreadPool(2)
        try {
            repeat(20) {
                val operations = ModelFileOperations()
                operations.beginDownload()
                val partFile = File.createTempFile("whisper-race", ".part")
                val finalFile = File(partFile.parentFile, "${partFile.name}.bin")
                partFile.writeText("verified model")
                val startTogether = CountDownLatch(1)

                val install = executor.submit<Boolean> {
                    startTogether.await()
                    try {
                        operations.install(
                            partFile = partFile,
                            finalFile = finalFile,
                            checkActive = {},
                            checkCancelled = {},
                            onInstalled = {}
                        )
                    } catch (_: CancellationException) {
                        false
                    }
                }
                val cancel = executor.submit<Boolean> {
                    startTogether.await()
                    operations.cancelAndDelete(partFile, finalFile, deleteFinalFile = true)
                }

                startTogether.countDown()
                assertTrue(cancel.get(5, TimeUnit.SECONDS))
                install.get(5, TimeUnit.SECONDS)
                assertFalse(partFile.exists())
                assertFalse(finalFile.exists())
            }
        } finally {
            executor.shutdownNow()
        }
    }
}
