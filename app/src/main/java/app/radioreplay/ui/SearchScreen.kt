package app.radioreplay.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import java.text.Normalizer

/** Search across every live station and every replay show. */
@Composable
fun SearchScreen(vm: AppViewModel, onOpenShow: (String, String) -> Unit, onOpenPlayer: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var fieldFocused by remember { mutableStateOf(false) }
    val live by vm.live.collectAsStateWithLifecycle()
    val showsMap by vm.shows.collectAsStateWithLifecycle()
    val fieldFocus = remember { FocusRequester() }

    val q = fold(query.trim())
    val stations = (live as? Load.Ready)?.value.orEmpty()
        .filter { q.isNotEmpty() && (fold(it.name).contains(q) || fold(it.city.orEmpty()).contains(q) || fold(it.category.label).contains(q)) }
    val shows = vm.stations.flatMap { st -> (showsMap[st.id] as? Load.Ready)?.value.orEmpty().map { ShowRef(st.id, it) } }
        .filter { q.isNotEmpty() && (fold(it.show.name).contains(q) || fold(it.show.host.orEmpty()).contains(q)) }

    Column(Modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wordmark(24)
            Box(
                Modifier.padding(start = 30.dp).weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp))
                    .background(Mouja.Surface)
                    .border(if (fieldFocused) 2.dp else 1.dp, if (fieldFocused) Mouja.GoldLight else Mouja.Line, RoundedCornerShape(26.dp))
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text("Rechercher une radio, une émission, une ville…", style = Mouja.Body.copy(color = Mouja.Muted, fontSize = 16.sp))
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = Mouja.Body.copy(fontSize = 17.sp),
                    cursorBrush = SolidColor(Mouja.Gold),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus).onFocusChanged { fieldFocused = it.isFocused },
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(top = 18.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (q.isEmpty()) {
                item { Text("Tapez un nom : « Mars », « Amazigh », « Agadir », « Momo »…", style = Mouja.Meta.copy(fontSize = 14.sp)) }
            } else if (stations.isEmpty() && shows.isEmpty()) {
                item { Text("Aucun résultat pour « $query ».", style = Mouja.Body) }
            }
            if (stations.isNotEmpty()) item {
                SectionTitle("Radios", "راديوهات", badge = "${stations.size}")
                LiveRow(stations, vm, onOpenPlayer)
            }
            if (shows.isNotEmpty()) item {
                SectionTitle("Émissions", "البرامج", badge = "${shows.size}")
                PosterRow(shows, onOpenShow)
            }
        }
    }

    LaunchedEffect(Unit) { runCatching { fieldFocus.requestFocus() } }
}

/** Lowercase without accents, so "sante" finds "Santé". */
private fun fold(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
