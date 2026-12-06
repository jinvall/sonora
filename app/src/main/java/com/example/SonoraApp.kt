package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.feature.daw.DawScreen
import com.example.feature.instruments.InstrumentsScreen
import com.example.feature.library.LibraryScreen
import com.example.feature.listening.ListenScreen
import com.example.feature.lyrics.LyricsScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.tabs.LiveTabsScreen
import com.example.feature.tuner.TunerScreen
import com.example.ui.navigation.SonoraDestination
import com.example.ui.navigation.SonoraRoute
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SonoraApp(viewModel: SonoraViewModel) {
  val context = LocalContext.current
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val snackbarHostState = remember { SnackbarHostState() }
  val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
  val scope = rememberCoroutineScope()

  val snapshot by viewModel.analysisSnapshot.collectAsStateWithLifecycle()
  val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
  val profiles by viewModel.profiles.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val sessions by viewModel.sessions.collectAsStateWithLifecycle()
  val snippets by viewModel.snippets.collectAsStateWithLifecycle()
  val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
  val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
  val lyricsTrack by viewModel.lyricsTrack.collectAsStateWithLifecycle()
  val partialVocalText by viewModel.partialVocalText.collectAsStateWithLifecycle()
  val isDictatingLyrics by viewModel.isDictatingLyrics.collectAsStateWithLifecycle()
  val tunerState by viewModel.tunerState.collectAsStateWithLifecycle()
  val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
  val aiInsightState by viewModel.aiInsightState.collectAsStateWithLifecycle()
  val audioInputDevices by viewModel.audioInputDevices.collectAsStateWithLifecycle()
  val selectedInputId by viewModel.selectedInputDeviceId.collectAsStateWithLifecycle()
  val midiDevices by viewModel.midiDevices.collectAsStateWithLifecycle()
  val midiLogs by viewModel.midiLogs.collectAsStateWithLifecycle()
  val midiConfig by viewModel.midiConfig.collectAsStateWithLifecycle()
  val dawBridgeConfig by viewModel.dawBridgeConfig.collectAsStateWithLifecycle()
  val hasMicPermission by viewModel.hasMicPermission.collectAsStateWithLifecycle()
  val isRecordingWav by viewModel.isRecordingWav.collectAsStateWithLifecycle()
  val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

  var showSaveSessionDialog by remember { mutableStateOf(false) }

  // Sync initial mic permission state
  LaunchedEffect(Unit) {
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
    viewModel.setMicPermissionGranted(granted)
  }

  LaunchedEffect(statusMessage) {
    statusMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusMessage()
    }
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
    onResult = { granted -> viewModel.setMicPermissionGranted(granted) },
  )

  val audioFilePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri ->
      uri?.let {
        val name = resolveDisplayName(context, it) ?: "Imported Audio"
        viewModel.importAndAnalyzeAudioUri(it, name)
      }
    },
  )

  val lrcFilePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri ->
      uri?.let {
        val name = resolveDisplayName(context, it) ?: "Imported Lyrics"
        val text = context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }.orEmpty()
        viewModel.importLyricsText(name, text)
      }
    },
  )

  val exportMidiLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("audio/midi"),
    onResult = { uri -> uri?.let { viewModel.exportCurrentTabMidi(it) } },
  )

  val exportXmlLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/vnd.recordare.musicxml+xml"),
    onResult = { uri -> uri?.let { viewModel.exportCurrentTabMusicXml(it) } },
  )

  val exportWavLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("audio/wav"),
    onResult = { uri -> uri?.let { viewModel.exportCurrentTabWav(it) } },
  )

  val exportBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
    onResult = { uri -> uri?.let { viewModel.exportLibraryBackup(it) } },
  )

  val restoreBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri -> uri?.let { viewModel.restoreLibraryBackup(it) } },
  )

  fun navigateTo(route: SonoraRoute) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  val currentDestination = SonoraDestination.entries.firstOrNull { dest ->
    navBackStackEntry?.destination?.hasRoute(dest.route::class) == true
  } ?: SonoraDestination.LISTEN

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isWideScreen = maxWidth >= 720.dp

    val primaryBottomDestinations = listOf(
      SonoraDestination.LISTEN,
      SonoraDestination.LIVE_TABS,
      SonoraDestination.LYRICS,
      SonoraDestination.TUNER,
      SonoraDestination.LIBRARY,
    )

    ModalNavigationDrawer(
      drawerState = drawerState,
      gesturesEnabled = !isWideScreen,
      drawerContent = {
        ModalDrawerSheet {
          Column(
            modifier = Modifier
              .padding(16.dp)
              .verticalScroll(rememberScrollState()),
          ) {
            Text(
              text = "SONORA STUDIO",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "${activeProfile.name} • ${activeProfile.tuningName}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            SonoraDestination.entries.forEach { dest ->
              NavigationDrawerItem(
                selected = currentDestination == dest,
                onClick = {
                  scope.launch { drawerState.close() }
                  navigateTo(dest.route)
                },
                icon = { Icon(destinationIcon(dest), contentDescription = null) },
                label = { Text(dest.label) },
                modifier = Modifier.testTag("drawer_nav_${dest.name.lowercase()}"),
              )
            }
          }
        }
      },
    ) {
      Row(modifier = Modifier.fillMaxSize()) {
        if (isWideScreen) {
          NavigationRail(
            modifier = Modifier.fillMaxHeight(),
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            Spacer(modifier = Modifier.padding(top = 12.dp))
            SonoraDestination.entries.forEach { dest ->
              NavigationRailItem(
                selected = currentDestination == dest,
                onClick = { navigateTo(dest.route) },
                icon = { Icon(destinationIcon(dest), contentDescription = dest.label) },
                label = { Text(dest.shortLabel) },
                modifier = Modifier.testTag("rail_nav_${dest.name.lowercase()}"),
              )
            }
          }
        }

        Scaffold(
          modifier = Modifier.weight(1f),
          contentWindowInsets = WindowInsets.safeDrawing,
          snackbarHost = { SnackbarHost(snackbarHostState) },
          topBar = {
            TopAppBar(
              colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
              ),
              navigationIcon = {
                if (!isWideScreen) {
                  IconButton(
                    onClick = { scope.launch { drawerState.open() } },
                    modifier = Modifier.testTag("open_drawer_button"),
                  ) {
                    Icon(Icons.Filled.Menu, contentDescription = "Open Studio Navigation")
                  }
                }
              },
              title = {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = "SONORA",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text = "/ ${currentDestination.label}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              },
              actions = {
                IconButton(
                  onClick = { navigateTo(SonoraRoute.Instruments) },
                  modifier = Modifier.testTag("topbar_instruments_button"),
                ) {
                  Icon(Icons.Filled.Piano, contentDescription = "Instruments")
                }
                IconButton(
                  onClick = { navigateTo(SonoraRoute.DawMidi) },
                  modifier = Modifier.testTag("topbar_daw_button"),
                ) {
                  Icon(Icons.Filled.Cable, contentDescription = "DAW & MIDI")
                }
                IconButton(
                  onClick = { navigateTo(SonoraRoute.Settings) },
                  modifier = Modifier.testTag("topbar_settings_button"),
                ) {
                  Icon(Icons.Filled.Settings, contentDescription = "Settings")
                }
              },
            )
          },
          bottomBar = {
            if (!isWideScreen) {
              NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                primaryBottomDestinations.forEach { dest ->
                  NavigationBarItem(
                    selected = currentDestination == dest,
                    onClick = { navigateTo(dest.route) },
                    icon = { Icon(destinationIcon(dest), contentDescription = dest.label) },
                    label = { Text(dest.shortLabel) },
                    modifier = Modifier.testTag("bottom_nav_${dest.name.lowercase()}"),
                  )
                }
              }
            }
          },
        ) { innerPadding ->
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
          ) {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            ) {
              NavHost(
                navController = navController,
                startDestination = SonoraRoute.Listen,
              ) {
                composable<SonoraRoute.Listen> {
                  ListenScreen(
                    snapshot = snapshot,
                    activeProfile = activeProfile,
                    inputDevices = audioInputDevices,
                    selectedDeviceId = selectedInputId,
                    hasMicPermission = hasMicPermission,
                    isRecordingWav = isRecordingWav,
                    showConfidenceBadges = settings.showConfidenceBadges,
                    onRequestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onToggleListening = { viewModel.toggleListening() },
                    onToggleRecording = { viewModel.toggleWavRecording() },
                    onSelectDevice = { viewModel.selectAudioInputDevice(it) },
                    onSelectIsolation = { viewModel.selectIsolatedInstrument(it) },
                    onImportAudioFile = { audioFilePicker.launch(arrayOf("audio/*")) },
                    onRunCalibrationRiff = { viewModel.runDiagnosticCalibrationRiff() },
                    onOpenLiveTabs = { navigateTo(SonoraRoute.LiveTabs) },
                    onSaveSession = { showSaveSessionDialog = true },
                  )
                }

                composable<SonoraRoute.LiveTabs> {
                  LiveTabsScreen(
                    document = currentTab,
                    activeProfile = activeProfile,
                    syncStatus = syncStatus,
                    playbackState = playbackState,
                    lyricsTrack = lyricsTrack,
                    aiInsightState = aiInsightState,
                    cloudAiConsentGranted = settings.cloudAiConsentGranted,
                    onTogglePlay = { viewModel.toggleTabPlayback() },
                    onSeekMs = { viewModel.seekTabPosition(it) },
                    onAdjustSyncOffset = { viewModel.adjustSyncOffset(it) },
                    onSetTempoMultiplier = { viewModel.setTempoMultiplier(it) },
                    onSetNotationMode = { viewModel.setNotationMode(it) },
                    onToggleLyricsOverlay = { viewModel.toggleLyricsOverlay() },
                    onEditNote = { evId, nId, sIdx, fret, tech ->
                      viewModel.editTabNote(evId, nId, sIdx, fret, tech)
                    },
                    onAddManualNote = { sIdx, fret -> viewModel.addManualTabNote(sIdx, fret) },
                    onRequestAiInsight = { viewModel.requestCloudAiArrangementInsight() },
                    onSaveSession = { showSaveSessionDialog = true },
                    onExportMidi = { exportMidiLauncher.launch("${currentTab?.title ?: "sonora_tab"}.mid") },
                    onExportMusicXml = { exportXmlLauncher.launch("${currentTab?.title ?: "sonora_tab"}.musicxml") },
                    onExportWav = { exportWavLauncher.launch("${currentTab?.title ?: "sonora_tab"}.wav") },
                    onRunCalibrationRiff = { viewModel.runDiagnosticCalibrationRiff() },
                  )
                }

                composable<SonoraRoute.Lyrics> {
                  LyricsScreen(
                    lyricsTrack = lyricsTrack,
                    syncStatus = syncStatus,
                    isDictating = isDictatingLyrics,
                    partialVocalText = partialVocalText,
                    onToggleVocalDictation = {
                      if (!hasMicPermission) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                      } else {
                        viewModel.toggleVocalDictation()
                      }
                    },
                    onImportLyricsText = { title, text -> viewModel.importLyricsText(title, text) },
                    onImportLrcFile = { lrcFilePicker.launch(arrayOf("text/*", "application/octet-stream")) },
                    onStampLineNow = { viewModel.stampLyricLineNow(it) },
                  )
                }

                composable<SonoraRoute.Tuner> {
                  TunerScreen(
                    snapshot = snapshot,
                    activeProfile = activeProfile,
                    tunerState = tunerState,
                    a4ReferenceHz = settings.a4ReferenceHz,
                    hasMicPermission = hasMicPermission,
                    onRequestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onToggleListening = { viewModel.toggleListening() },
                    onSelectString = { viewModel.selectTunerString(it) },
                    onSetA4Calibration = { viewModel.setA4Calibration(it) },
                    onPlayReferenceTone = { strIdx -> viewModel.playVirtualInstrumentNote(strIdx, 0) },
                  )
                }

                composable<SonoraRoute.Instruments> {
                  InstrumentsScreen(
                    profiles = profiles,
                    activeProfile = activeProfile,
                    onSelectActive = { viewModel.selectActiveProfile(it) },
                    onSaveProfile = { viewModel.saveInstrumentProfile(it) },
                    onDuplicateProfile = { viewModel.duplicateInstrumentProfile(it) },
                    onDeleteProfile = { viewModel.deleteInstrumentProfile(it) },
                  )
                }

                composable<SonoraRoute.Library> {
                  LibraryScreen(
                    sessions = sessions,
                    snippets = snippets,
                    onOpenSession = { session ->
                      viewModel.loadSession(session)
                      navigateTo(SonoraRoute.LiveTabs)
                    },
                    onToggleFavorite = { viewModel.toggleSessionFavorite(it) },
                    onDeleteSession = { viewModel.deleteSession(it) },
                    onDeleteSnippet = { viewModel.deleteSnippet(it) },
                    onExportBackup = { exportBackupLauncher.launch("sonora_library_backup.json") },
                    onRestoreBackup = { restoreBackupLauncher.launch(arrayOf("application/json", "text/*")) },
                  )
                }

                composable<SonoraRoute.DawMidi> {
                  DawScreen(
                    activeProfile = activeProfile,
                    midiDevices = midiDevices,
                    midiLogs = midiLogs,
                    midiConfig = midiConfig,
                    dawBridgeConfig = dawBridgeConfig,
                    hasTabToExport = currentTab != null,
                    onRefreshMidi = { viewModel.container.midiController.refreshDevices() },
                    onConnectMidi = { viewModel.connectMidiDevice(it) },
                    onDisconnectMidi = { viewModel.disconnectMidiDevice() },
                    onPlayVirtualFret = { sIdx, fret -> viewModel.playVirtualInstrumentNote(sIdx, fret) },
                    onSendTransportStart = { viewModel.container.midiController.sendTransportStart() },
                    onSendTransportStop = { viewModel.container.midiController.sendTransportStop() },
                    onSendProgramChange = { prg ->
                      viewModel.container.midiController.sendProgramChange(midiConfig.outputChannel, prg)
                    },
                    onUpdateMidiConfig = { viewModel.updateMidiConfig(it) },
                    onUpdateDawBridgeConfig = { viewModel.updateDawBridgeConfig(it) },
                    onSendTestOsc = { viewModel.sendTestOscPing() },
                    onExportMidi = { exportMidiLauncher.launch("${currentTab?.title ?: "sonora_tab"}.mid") },
                    onExportMusicXml = { exportXmlLauncher.launch("${currentTab?.title ?: "sonora_tab"}.musicxml") },
                    onExportWav = { exportWavLauncher.launch("${currentTab?.title ?: "sonora_tab"}.wav") },
                  )
                }

                composable<SonoraRoute.Settings> {
                  SettingsScreen(
                    settings = settings,
                    onUpdateSettings = { viewModel.updateSettings(it) },
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showSaveSessionDialog) {
    SaveSessionDialog(
      defaultTitle = currentTab?.title ?: "Session ${sessions.size + 1}",
      onDismiss = { showSaveSessionDialog = false },
      onSave = { title, tags ->
        viewModel.saveCurrentSessionToLibrary(title, tags)
        showSaveSessionDialog = false
      },
    )
  }
}

@Composable
private fun SaveSessionDialog(
  defaultTitle: String,
  onDismiss: () -> Unit,
  onSave: (String, String) -> Unit,
) {
  var title by remember { mutableStateOf(defaultTitle) }
  var tags by remember { mutableStateOf("live, guitar") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Save Transcription Session") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Session Title") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = tags,
          onValueChange = { tags = it },
          label = { Text("Tags (comma separated)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(onClick = { onSave(title, tags) }) { Text("Save Offline") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

private fun destinationIcon(dest: SonoraDestination): ImageVector = when (dest) {
  SonoraDestination.LISTEN -> Icons.Filled.Mic
  SonoraDestination.LIVE_TABS -> Icons.Filled.MusicNote
  SonoraDestination.LYRICS -> Icons.Filled.Subtitles
  SonoraDestination.TUNER -> Icons.Filled.Tune
  SonoraDestination.INSTRUMENTS -> Icons.Filled.Piano
  SonoraDestination.LIBRARY -> Icons.Filled.LibraryMusic
  SonoraDestination.DAW_MIDI -> Icons.Filled.Cable
  SonoraDestination.SETTINGS -> Icons.Filled.Settings
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
  return runCatching {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
      val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
      if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
    }
  }.getOrNull()
}
