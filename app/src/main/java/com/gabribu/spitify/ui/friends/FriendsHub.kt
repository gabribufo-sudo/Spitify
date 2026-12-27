package com.gabribu.spitify.ui.friends

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gabribu.spitify.R
import com.gabribu.spitify.data.friends.FriendsRepository
import com.gabribu.spitify.data.friends.NearbyFriendPeer
import com.gabribu.spitify.data.friends.NearbyFriendsDiscovery
import com.gabribu.spitify.data.friends.SpitifyFriendEntity
import com.gabribu.spitify.data.friends.isWrappedPartySeason
import com.gabribu.spitify.ui.common.ArtworkImage
import com.gabribu.spitify.ui.shell.FloatingNavDefaults
import com.gabribu.spitify.ui.stats.artistInitials
import com.gabribu.spitify.ui.stats.formatItalianNumber
import com.gabribu.spitify.ui.stats.monogramGradientFor
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class FriendsHubViewModel @Inject constructor(
    private val friendsRepository: FriendsRepository,
    private val nearbyDiscovery: NearbyFriendsDiscovery,
) : ViewModel() {
    val friends: StateFlow<List<SpitifyFriendEntity>> = friendsRepository.friends
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val nearbyPeers: StateFlow<List<NearbyFriendPeer>> = nearbyDiscovery.peers
    val isScanningNearby: StateFlow<Boolean> = nearbyDiscovery.isScanning

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _hasBtPermission = MutableStateFlow(nearbyDiscovery.hasBluetoothScanPermission())
    val hasBtPermission: StateFlow<Boolean> = _hasBtPermission.asStateFlow()

    fun requiredBluetoothPermissions(): Array<String> = nearbyDiscovery.requiredBluetoothPermissions()

    fun refreshPermissionFlag() {
        _hasBtPermission.value = nearbyDiscovery.hasBluetoothScanPermission()
    }

    fun startNearbyScan() {
        refreshPermissionFlag()
        viewModelScope.launch {
            val self = runCatching { friendsRepository.loadSelfSnapshot() }.getOrNull()
            nearbyDiscovery.start(
                myUsername = self?.username ?: "spitify",
                myDisplayName = self?.displayName ?: "Spitify",
                myMinutes = self?.totalMinutes ?: 0L,
            )
        }
    }

    fun stopNearbyScan() {
        nearbyDiscovery.stop()
    }

    fun addFromNearby(peer: NearbyFriendPeer, onAdded: (SpitifyFriendEntity) -> Unit) {
        viewModelScope.launch {
            val saved = friendsRepository.addFromNearby(peer)
            onAdded(saved)
        }
    }

    fun addByQuery(query: String, onDone: (Result<SpitifyFriendEntity>) -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val result = friendsRepository.addByQuery(query)
            _busy.value = false
            onDone(result)
        }
    }

    suspend fun buildMyInviteLink(): String = friendsRepository.buildMyInviteLink()

    fun togglePinned(friend: SpitifyFriendEntity) {
        viewModelScope.launch { friendsRepository.togglePinned(friend) }
    }

    fun removeFriend(id: String) {
        viewModelScope.launch { friendsRepository.remove(id) }
    }

    override fun onCleared() {
        nearbyDiscovery.stop()
        super.onCleared()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AmicizieTabContent(
    listTopInset: Dp,
    onStartJam: (selectedFriendIds: List<String>) -> Unit,
    onStartWrappedParty: (selectedFriendIds: List<String>) -> Unit,
    onOpenFriendProfile: (username: String, displayName: String?, avatarUrl: String?) -> Unit,
    viewModel: FriendsHubViewModel = hiltViewModel(),
) {
    val friends by viewModel.friends.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    val showWrappedPartyButton = remember { isWrappedPartySeason() }

    LaunchedEffect(friends) {
        val validIds = friends.mapTo(HashSet()) { it.id }
        selectedIds = selectedIds.filterTo(HashSet()) { it in validIds }
        if (friends.isEmpty()) selectionMode = false
    }

    // FloatingNavDefaults.contentBottomPadding() already includes mini-player clearance + safe inset.
    val navAndMiniClearance = FloatingNavDefaults.contentBottomPadding()

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = listTopInset + 10.dp,
                bottom = navAndMiniClearance + 92.dp,
                start = 16.dp,
                end = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "amicizie_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.friends_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (selectionMode && selectedIds.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.friends_selected_count, selectedIds.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            onClick = { showAddSheet = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.friends_add),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        if (friends.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = {
                                    selectionMode = !selectionMode
                                    if (!selectionMode) selectedIds = emptySet()
                                },
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(40.dp),
                            ) {
                                Text(
                                    text = stringResource(if (selectionMode) R.string.friends_done else R.string.friends_select),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }

            if (friends.isEmpty()) {
                item(key = "amicizie_empty") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.friends_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.friends_empty_sub),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Button(
                                onClick = { showAddSheet = true },
                                shape = RoundedCornerShape(50),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.friends_add_sheet_title), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                items(friends, key = { it.id }) { friend ->
                    val isSelected = friend.id in selectedIds
                    val rowBg by animateColorAsState(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        label = "friendRowBg",
                    )
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = rowBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) {
                                        selectedIds = if (isSelected) selectedIds - friend.id else selectedIds + friend.id
                                    } else {
                                        onOpenFriendProfile(friend.username, friend.displayName, friend.avatarUrl)
                                    }
                                },
                                onLongClick = {
                                    if (!selectionMode) {
                                        selectionMode = true
                                        selectedIds = setOf(friend.id)
                                    } else {
                                        viewModel.togglePinned(friend)
                                    }
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FriendAvatar(
                                displayName = friend.displayName,
                                avatarUrl = friend.avatarUrl,
                                size = 46.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = friend.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (friend.isPinned) {
                                        Icon(
                                            Icons.Rounded.PushPin,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                                val sub = buildString {
                                    append("@").append(friend.username)
                                    if (friend.totalMinutes > 0L) {
                                        append(" • ")
                                        append(context.getString(R.string.friends_minutes_short, formatItalianNumber(friend.totalMinutes)))
                                    }
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (selectionMode) {
                                // WhatsApp-style circular checkmark badge
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        )
                                        .border(
                                            width = 2.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            } else {
                                IconButton(
                                    onClick = { viewModel.removeFriend(friend.id) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Remove",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom actions immediately above mini-player / bottom navigation pill
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = navAndMiniClearance + 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = { onStartJam(selectedIds.toList()) },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50)),
            ) {
                Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
                Text(
                    text = stringResource(R.string.friends_start_jam),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (showWrappedPartyButton) {
                val partyBrush = remember {
                    Brush.linearGradient(
                        listOf(Color(0xFF3B1D8E), Color(0xFF7C3AED), Color(0xFFFF2E93)),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(partyBrush)
                        .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                        .clickable { onStartWrappedParty(selectedIds.toList()) },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Celebration,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.friends_start_wrapped_party),
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddFriendBottomSheet(
            viewModel = viewModel,
            onDismiss = { showAddSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFriendBottomSheet(
    viewModel: FriendsHubViewModel,
    onDismiss: () -> Unit,
) {
    val nearbyPeers by viewModel.nearbyPeers.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanningNearby.collectAsStateWithLifecycle()
    val hasBtPerm by viewModel.hasBtPermission.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var inviteLink by remember { mutableStateOf("") }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.stopNearbyScan()
        viewModel.startNearbyScan()
    }

    LaunchedEffect(Unit) {
        inviteLink = runCatching { viewModel.buildMyInviteLink() }.getOrDefault("")
    }

    DisposableEffect(Unit) {
        viewModel.startNearbyScan()
        onDispose { viewModel.stopNearbyScan() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.friends_add_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
            )

            // 1. Nearby Spitify discovery (Wi-Fi NSD + optional Bluetooth LE)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Radar,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.friends_nearby_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                    }

                    if (!hasBtPerm) {
                        OutlinedButton(
                            onClick = { btPermissionLauncher.launch(viewModel.requiredBluetoothPermissions()) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.friends_nearby_enable_bt), fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (nearbyPeers.isEmpty()) {
                        Text(
                            text = stringResource(
                                if (isScanning) R.string.friends_nearby_scanning else R.string.friends_nearby_none,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        nearbyPeers.forEach { peer ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FriendAvatar(displayName = peer.displayName, avatarUrl = null, size = 38.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.friends_nearby_banner),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${peer.displayName} (@${peer.username})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            viewModel.addFromNearby(peer) { added ->
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.friends_added_toast, added.displayName),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        },
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) {
                                        Text(stringResource(R.string.friends_add_btn), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Search by username, email or pasted invite link
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.friends_search_label)) },
                placeholder = { Text(stringResource(R.string.friends_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = {
                    viewModel.addByQuery(query) { result ->
                        result.onSuccess { added ->
                            query = ""
                            Toast.makeText(
                                context,
                                context.getString(R.string.friends_added_toast, added.displayName),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = query.isNotBlank() && !busy,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text(stringResource(R.string.friends_add_btn), fontWeight = FontWeight.Bold)
                }
            }

            // 3. Share Friend Link (WhatsApp / system share sheet)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            val link = inviteLink.ifBlank { runCatching { viewModel.buildMyInviteLink() }.getOrDefault("spitify://friend") }
                            inviteLink = link
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Aggiungimi su Spitify per Jam e Wrapped Party!\n$link",
                                )
                            }
                            context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.friends_share_link)))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.friends_share_link), fontWeight = FontWeight.ExtraBold)
                }

                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            val link = inviteLink.ifBlank { runCatching { viewModel.buildMyInviteLink() }.getOrDefault("spitify://friend") }
                            clipboard.setText(AnnotatedString(link))
                            Toast.makeText(context, context.getString(R.string.friends_link_copied), Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.size(48.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.friends_link_copied), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
fun FriendAvatar(
    displayName: String,
    avatarUrl: String?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    if (!avatarUrl.isNullOrBlank()) {
        ArtworkImage(
            name = displayName,
            artist = displayName,
            embeddedUrl = avatarUrl,
            fallbackIcon = Icons.Rounded.AccountCircle,
            modifier = modifier.size(size).clip(CircleShape),
        )
    } else {
        val grad = remember(displayName) { monogramGradientFor(displayName) }
        val initials = remember(displayName) { artistInitials(displayName) }
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(Brush.linearGradient(grad)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = (size.value * 0.34f).sp,
            )
        }
    }
}

/**
 * Compact friend invite bar reused inside SpitifyJamSheet and JamScreen so users
 * can invite friends from Amicizie or by email/username directly into a Jam.
 */
@Composable
fun JamInviteFriendsSection(
    roomCode: String,
    inviteLink: String,
    modifier: Modifier = Modifier,
    viewModel: FriendsHubViewModel = hiltViewModel(),
) {
    val friends by viewModel.friends.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var directTarget by rememberSaveable { mutableStateOf("") }

    fun sendInvite(targetName: String, targetEmail: String = "") {
        val text = "Unisciti alla mia Spitify Jam ($roomCode): $inviteLink"
        if (targetEmail.contains("@")) {
            val mail = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:${Uri.encode(targetEmail)}")
                putExtra(Intent.EXTRA_SUBJECT, "Spitify Jam • $roomCode")
                putExtra(Intent.EXTRA_TEXT, text)
            }
            runCatching { context.startActivity(mail) }.onFailure {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(share, targetName))
            }
        } else {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, if (targetName.isNotBlank()) "Ciao $targetName! $text" else text)
            }
            context.startActivity(Intent.createChooser(share, targetName.ifBlank { "Spitify Jam" }))
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.jam_invite_friends),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )

            AnimatedVisibility(visible = friends.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(friends, key = { it.id }) { friend ->
                        Surface(
                            onClick = { sendInvite(friend.displayName, friend.email) },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FriendAvatar(friend.displayName, friend.avatarUrl, size = 24.dp)
                                Text(friend.displayName, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = directTarget,
                    onValueChange = { directTarget = it },
                    placeholder = { Text(stringResource(R.string.jam_invite_input_hint), fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = {
                        val target = directTarget.trim()
                        if (target.contains("@")) sendInvite(target.substringBefore("@"), target)
                        else sendInvite(target)
                    },
                    enabled = directTarget.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.jam_invite_send), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}
