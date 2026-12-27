package io.github.grzesiekkedzior.tunescape.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.core.net.toUri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.grzesiekkedzior.tunescape.BuildConfig
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.ui.components.ScreenSectionHeader
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

internal const val PROJECT_URL = io.github.grzesiekkedzior.tunescape.data.updates.PROJECT_URL

internal val notices = listOf(
    "credits.txt", "modules.txt", "androidx-LICENSE.txt", "source-attributions.txt",
    "kotlin-COPYRIGHT.txt", "kotlin-LICENSE.txt", "kotlin-gwt_license.txt",
    "kotlin-guava_license.txt", "kotlin-threetenbp_license.txt", "kotlin-boost_LICENSE.txt",
    "public-suffix-NOTICE.txt", "public-suffix-MPL-2.0.txt",
    "licenses/black-ops-one/OFL.txt", "licenses/black-ops-one/FONTLOG.txt",
    "licenses/black-ops-one/METADATA.pb", "licenses/orbitron/OFL.txt",
    "licenses/orbitron/AUTHORS.txt", "licenses/orbitron/CONTRIBUTORS.txt",
    "licenses/vt323/OFL.txt", "licenses/vt323/AUTHOR.txt", "licenses/vt323/CONTRIBUTORS.txt",
)

@Composable
internal fun AboutScreen(close: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(R.string.about) }
    val states = rememberSaveableStateHolder()
    val back = { if (page == R.string.about) close() else page = R.string.about }
    BackHandler(onBack = back)
    Column(Modifier.fillMaxWidth().padding(horizontal = Metrics.margin)) {
        SettingsLine(stringResource(R.string.back), stringResource(page),
            Modifier.clickable(role = Role.Button, onClick = back))
        states.SaveableStateProvider(page) {
            when (page) {
                R.string.about -> AboutMenu { page = it }
                R.string.privacy -> LazyColumn {
                    item { Paragraph(stringResource(R.string.privacy_details)) }
                }
                R.string.updates -> UpdateSettings()
                R.string.license -> Documents(listOf("LICENSE"))
                else -> Documents(notices)
            }
        }
    }
}

@Composable
private fun AboutMenu(open: (Int) -> Unit) {
    val context = LocalContext.current
    val icon = remember(context) {
        context.packageManager.getApplicationIcon(context.applicationInfo).toBitmap(192, 192).asImageBitmap()
    }
    LazyColumn(horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            Image(icon, null, Modifier.padding(top = Metrics.gap).size(72.dp))
            ScreenSectionHeader(stringResource(R.string.app_name))
            Text(stringResource(R.string.app_version, BuildConfig.VERSION_NAME), style = UiType.technical,
                color = UiColors.secondary)
            Paragraph(stringResource(R.string.project_owner, "grzesiekkedzior"))
        }
        item { ProjectLink(R.string.project_source, PROJECT_URL) }
        item { ProjectLink(R.string.project_issue, "$PROJECT_URL/issues") }
        items(listOf(R.string.license, R.string.third_party, R.string.privacy, R.string.updates)) { title ->
            SettingsLine(stringResource(title), if (title == R.string.license) stringResource(R.string.license_value) else "",
                Modifier.clickable(role = Role.Button) { open(title) })
        }
    }
}

@Composable
private fun ProjectLink(label: Int, url: String) {
    val context = LocalContext.current
    SettingsLine(stringResource(label), stringResource(R.string.app_name),
        Modifier.clickable(role = Role.Button) { context.openProjectPage(url) })
}

internal fun android.content.Context.openProjectPage(url: String): Boolean {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
        return true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.browser_missing, Toast.LENGTH_LONG).show()
    } catch (_: SecurityException) {
        Toast.makeText(this, R.string.browser_missing, Toast.LENGTH_LONG).show()
    }
    return false
}

@Composable
private fun Documents(paths: List<String>) {
    val assets = LocalContext.current.assets
    val error = stringResource(R.string.read_failed)
    val sections by produceState<List<Pair<String, List<String>>>>(emptyList(), paths, error) {
        value = withContext(Dispatchers.IO) {
            paths.map { path ->
                val paragraphs = try {
                    assets.open(path).bufferedReader().use { reader ->
                        reader.readText().split(Regex("\\r?\\n\\r?\\n"))
                    }
                } catch (_: IOException) {
                    listOf(error)
                }
                path to paragraphs
            }
        }
    }
    LazyColumn {
        for ((path, paragraphs) in sections) {
            item(key = path) { ScreenSectionHeader(path) }
            items(paragraphs) { paragraph -> Paragraph(paragraph) }
        }
    }
}
@Composable
private fun Paragraph(value: String) {
    SelectionContainer {
        Text(value, Modifier.padding(vertical = Metrics.gap), color = UiColors.text, style = UiType.body)
    }
}
