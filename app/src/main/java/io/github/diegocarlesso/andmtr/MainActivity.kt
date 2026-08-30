package io.github.diegocarlesso.andmtr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import io.github.diegocarlesso.andmtr.ui.MtrActions
import io.github.diegocarlesso.andmtr.ui.MtrScreen
import io.github.diegocarlesso.andmtr.ui.MtrViewModel
import io.github.diegocarlesso.andmtr.ui.WinColors

class MainActivity : ComponentActivity() {

    private val viewModel: MtrViewModel by viewModels()

    /** Content waiting for the user to pick a destination in the system file picker. */
    private var pendingExport: String? = null

    private val createTextDocument =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain"), ::writeReport)

    private val createHtmlDocument =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/html"), ::writeReport)

    override fun onCreate(savedInstanceState: Bundle?) {
        val transparent = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparent, navigationBarStyle = transparent)
        super.onCreate(savedInstanceState)

        setContent {
            LaunchedEffect(viewModel.isRunning) {
                if (viewModel.isRunning) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
            Box(Modifier.fillMaxSize().background(WinColors.Dialog)) {
                MtrScreen(
                    viewModel = viewModel,
                    actions = MtrActions(
                        onCopyText = {
                            copyPlain(getString(R.string.app_name), viewModel.textReport())
                            toast(getString(R.string.msg_copied_text))
                        },
                        onCopyHtml = {
                            copyHtml(viewModel.textReport(), viewModel.htmlReport())
                            toast(getString(R.string.msg_copied_html))
                        },
                        onExportText = {
                            pendingExport = viewModel.textReport()
                            createTextDocument.launch(viewModel.reportFileName("txt"))
                        },
                        onExportHtml = {
                            pendingExport = viewModel.htmlReport()
                            createHtmlDocument.launch(viewModel.reportFileName("html"))
                        },
                        onCopyValue = { label, value ->
                            copyPlain(label, value)
                            toast(getString(R.string.msg_copied_generic))
                        },
                        onOpenUrl = ::openInBrowser,
                        onExit = { finish() },
                    ),
                )
            }
        }
    }

    private fun openInBrowser(url: String) {
        val opened = runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.isSuccess
        if (!opened) toast(getString(R.string.msg_no_browser))
    }

    private fun writeReport(uri: Uri?) {
        val content = pendingExport
        pendingExport = null
        if (uri == null || content == null) return
        val result = runCatching {
            contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray())
            } ?: error("no stream")
        }
        toast(
            if (result.isSuccess) {
                getString(R.string.msg_export_ok)
            } else {
                getString(R.string.msg_export_failed)
            },
        )
    }

    private fun clipboard(): ClipboardManager =
        getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private fun copyPlain(label: String, text: String) {
        clipboard().setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun copyHtml(plain: String, html: String) {
        clipboard().setPrimaryClip(
            ClipData.newHtmlText(getString(R.string.app_name), plain, html),
        )
    }

    /** Android 13 shows its own clipboard confirmation, so stay quiet there. */
    private fun toast(message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            message.startsWith(getString(R.string.msg_copied_prefix))
        ) {
            return
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
