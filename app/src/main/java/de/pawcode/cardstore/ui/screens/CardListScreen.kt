package de.pawcode.cardstore.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simonsickle.compose.barcodes.BarcodeType
import de.pawcode.cardstore.R
import de.pawcode.cardstore.data.database.classes.CardWithLabels
import de.pawcode.cardstore.data.database.classes.EXAMPLE_CARD_WITH_LABELS
import de.pawcode.cardstore.data.database.entities.CardEntity
import de.pawcode.cardstore.data.database.entities.EXAMPLE_LABEL_LIST
import de.pawcode.cardstore.data.database.entities.LabelEntity
import de.pawcode.cardstore.data.enums.SortAttribute
import de.pawcode.cardstore.data.managers.PreferencesManager
import de.pawcode.cardstore.data.services.DeeplinkService
import de.pawcode.cardstore.data.services.ReviewService
import de.pawcode.cardstore.navigation.Navigator
import de.pawcode.cardstore.navigation.ScreenAbout
import de.pawcode.cardstore.navigation.ScreenCardEdit
import de.pawcode.cardstore.navigation.ScreenLabelList
import de.pawcode.cardstore.ui.components.AppBar
import de.pawcode.cardstore.ui.components.CardsListComponent
import de.pawcode.cardstore.ui.components.DropdownOption
import de.pawcode.cardstore.ui.components.FAVORITES_LABEL_ID
import de.pawcode.cardstore.ui.components.LabelsListComponent
import de.pawcode.cardstore.ui.components.SelectDropdownMenu
import de.pawcode.cardstore.ui.dialogs.ConfirmDialog
import de.pawcode.cardstore.ui.sheets.ImportCardSheet
import de.pawcode.cardstore.ui.sheets.Option
import de.pawcode.cardstore.ui.sheets.OptionSheet
import de.pawcode.cardstore.ui.sheets.OptionSheetInfo
import de.pawcode.cardstore.ui.sheets.ShareCardSheet
import de.pawcode.cardstore.ui.sheets.ViewCardSheet
import de.pawcode.cardstore.ui.utils.BarcodeScanner
import de.pawcode.cardstore.ui.utils.PkpassFilePicker
import de.pawcode.cardstore.ui.viewmodels.CardViewModel
import de.pawcode.cardstore.utils.calculateCardScore
import de.pawcode.cardstore.utils.isLightColor
import de.pawcode.cardstore.utils.mapBarcodeFormat
import de.pawcode.cardstore.utils.parseDeeplink
import de.pawcode.cardstore.utils.parsePkpass
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun CardListScreen(navigator: Navigator, viewModel: CardViewModel = viewModel()) {
  val context = LocalContext.current
  val preferencesManager = remember { PreferencesManager(context) }
  val scope = rememberCoroutineScope()

  CardListScreenComponent(
    cardsFlow = viewModel.allCards,
    labelsFlow = viewModel.allLabels,
    sortByFlow = preferencesManager.sortAttribute,
    onCreateCard = { cardNumber, barcodeType ->
      if (cardNumber != null && barcodeType != null) {
        val deeplink = parseDeeplink(cardNumber)
        if (deeplink != null) {
          DeeplinkService.deeplinkReceived(deeplink)
          return@CardListScreenComponent
        }
      }

      navigator.navigate(ScreenCardEdit(cardNumber = cardNumber, barcodeType = barcodeType))
    },
    onImportCard = { importedCard, existingCard ->
      if (existingCard != null) {
        // Update existing card without affecting usage counters
        val updatedCard =
          existingCard.copy(
            storeName = importedCard.storeName,
            cardNumber = importedCard.cardNumber,
            barcodeFormat = importedCard.barcodeFormat,
            color = importedCard.color,
          )
        viewModel.updateCard(updatedCard)
        Toast.makeText(context, context.getString(R.string.update_card_success), Toast.LENGTH_SHORT)
          .show()
      } else {
        viewModel.insertCard(importedCard)
        Toast.makeText(context, context.getString(R.string.import_card_success), Toast.LENGTH_SHORT)
          .show()
      }
      DeeplinkService.clearDeeplink()
    },
    onEditCard = { card -> navigator.navigate(ScreenCardEdit(card.cardId)) },
    onShowCard = { viewModel.addUsage(it) },
    onPinShortcut = {
      viewModel.pinShortcut(it)
      Toast.makeText(context, context.getString(R.string.shortcut_added), Toast.LENGTH_SHORT).show()
    },
    onDeleteCard = {
      scope.launch {
        viewModel.deleteCard(it).join()
        Toast.makeText(context, context.getString(R.string.card_deleted), Toast.LENGTH_SHORT).show()
      }
    },
    onViewLabels = { navigator.navigate(ScreenLabelList) },
    onSortChange = { scope.launch { preferencesManager.saveSortAttribute(it) } },
    onToggleFavorite = { card ->
      viewModel.toggleFavorite(card)
      val message =
        if (card.isFavorite) context.getString(R.string.card_favorite_removed)
        else context.getString(R.string.card_favorite_added)
      Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    },
    onShowAbout = { navigator.navigate(ScreenAbout) },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardListScreenComponent(
  cardsFlow: Flow<List<CardWithLabels>>,
  labelsFlow: Flow<List<LabelEntity>>,
  sortByFlow: Flow<SortAttribute?>,
  onCreateCard: (cardNumber: String?, barcodeType: BarcodeType?) -> Unit,
  onImportCard: (importedCard: CardEntity, existingCard: CardEntity?) -> Unit,
  onEditCard: (CardEntity) -> Unit,
  onShowCard: (CardEntity) -> Unit,
  onPinShortcut: (CardEntity) -> Unit,
  onDeleteCard: (CardEntity) -> Unit,
  onViewLabels: () -> Unit,
  onSortChange: (SortAttribute) -> Unit,
  onToggleFavorite: (CardEntity) -> Unit,
  onShowAbout: () -> Unit,
) {
  val cards by cardsFlow.collectAsState(initial = emptyList())
  val labels by labelsFlow.collectAsState(initial = emptyList())
  val sortBy by sortByFlow.collectAsState(initial = null)

  var showCardSheet by remember { mutableStateOf<CardEntity?>(null) }
  var showCardOptionSheet by remember { mutableStateOf<CardEntity?>(null) }
  var showCardShareSheet by remember { mutableStateOf<CardEntity?>(null) }
  var showCardCreateSheet by remember { mutableStateOf(false) }
  var openDeleteDialog by remember { mutableStateOf<CardEntity?>(null) }
  var showBarcodeScanner by remember { mutableStateOf(false) }
  var showPkpassPicker by remember { mutableStateOf(false) }
  val showCardImportSheet by DeeplinkService.deeplinkFlow.collectAsState(initial = null)

  val listState = rememberLazyGridState()
  val cardSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
  val cardShareSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
  val cardImportSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
  val cardOptionSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
  val cardCreateSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)

  var selectedLabel by remember { mutableStateOf<String?>(null) }

  val hasFavorites by remember { derivedStateOf { cards.any { it.card.isFavorite } } }

  val cardsFiltered by remember {
    derivedStateOf {
      cards
        .filter {
          when (selectedLabel) {
            // No label selected, show all cards
            null -> true
            // Only show favorites
            FAVORITES_LABEL_ID -> it.card.isFavorite
            // Only show cards that are tagged with the selected label
            else -> it.labels.any { label -> label.labelId == selectedLabel }
          }
        }
        .map { it.card }
    }
  }
  val cardsSorted by
    rememberUpdatedState(
      when (sortBy) {
        SortAttribute.INTELLIGENT ->
          cardsFiltered.sortedWith(
            // Keep favorites at the top
            compareByDescending<CardEntity> { it.isFavorite }
              // Then compare by dynamic score
              .thenByDescending { calculateCardScore(it) },
          )
        SortAttribute.ALPHABETICALLY -> cardsFiltered.sortedBy { it.storeName }
        SortAttribute.RECENTLY_USED -> cardsFiltered.sortedByDescending { it.lastUsed }
        SortAttribute.MOST_USED -> cardsFiltered.sortedByDescending { it.useCount }
        else -> null
      },
    )

  val existingCardToUpdate by remember {
    derivedStateOf { cards.find { it.card.cardId == showCardImportSheet?.cardId }?.card }
  }

  LaunchedEffect(sortBy, selectedLabel) { listState.scrollToItem(0) }

  Scaffold(
    topBar = {
      AppBar(
        title = stringResource(R.string.app_name),
        actions = {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            IconButton(
              modifier =
                Modifier.size(
                  IconButtonDefaults.smallContainerSize(
                    IconButtonDefaults.IconButtonWidthOption.Wide,
                  ),
                ),
              onClick = { onShowAbout() },
              shapes =
                IconButtonDefaults.shapes(
                  shape = IconButtonDefaults.smallRoundShape,
                  pressedShape = IconButtonDefaults.smallPressedShape,
                ),
            ) {
              Icon(
                painterResource(R.drawable.info),
                contentDescription = stringResource(R.string.about),
                modifier = Modifier.size(IconButtonDefaults.smallIconSize),
              )
            }
            SelectDropdownMenu(
              icon = R.drawable.sort_solid,
              title = stringResource(R.string.cards_sort),
              value = sortBy,
              values =
                listOf(
                  DropdownOption(
                    title = stringResource(R.string.sort_intelligent),
                    icon = R.drawable.wand_shine_solid,
                    value = SortAttribute.INTELLIGENT,
                  ),
                  DropdownOption(
                    title = stringResource(R.string.sort_alphabetically),
                    icon = R.drawable.sort_by_alpha_solid,
                    value = SortAttribute.ALPHABETICALLY,
                  ),
                  DropdownOption(
                    title = stringResource(R.string.sort_most_used),
                    icon = R.drawable.trending_up_solid,
                    value = SortAttribute.MOST_USED,
                  ),
                  DropdownOption(
                    title = stringResource(R.string.sort_recently_used),
                    icon = R.drawable.history_solid,
                    value = SortAttribute.RECENTLY_USED,
                  ),
                ),
              onValueChange = { onSortChange(it) },
            )
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButtonMenu(
        expanded = showCardCreateSheet,
        button = {
          ExtendedFloatingActionButton(
            onClick = { showCardCreateSheet = !showCardCreateSheet },
            text = { Text(stringResource(R.string.cards_new)) },
            expanded = !showCardCreateSheet,
            icon = {
              Icon(
                painterResource(
                  if (showCardCreateSheet) {
                    R.drawable.close_solid
                  } else {
                    R.drawable.add_card
                  },
                ),
                contentDescription = stringResource(R.string.cards_new),
              )
            },
          )
        },
      ) {
        FloatingActionButtonMenuItem(
          onClick = {
            showBarcodeScanner = true
            showCardCreateSheet = false
          },
          text = { Text(stringResource(R.string.scan_barcode)) },
          icon = {
            Icon(painterResource(R.drawable.barcode_scanner_solid), contentDescription = null)
          },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
        )
        FloatingActionButtonMenuItem(
          onClick = {
            showPkpassPicker = true
            showCardCreateSheet = false
          },
          text = { Text(stringResource(R.string.card_create_pkpass)) },
          icon = { Icon(painterResource(R.drawable.file_open_solid), contentDescription = null) },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
        )
        FloatingActionButtonMenuItem(
          onClick = {
            onCreateCard(null, null)
            showCardCreateSheet = false
          },
          text = { Text(stringResource(R.string.card_create_manual)) },
          icon = { Icon(painterResource(R.drawable.edit_solid), contentDescription = null) },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
        )
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.padding(innerPadding).padding(horizontal = 8.dp)) {
      Box(modifier = Modifier.padding(vertical = 8.dp)) {
        LabelsListComponent(
          labels = labels,
          selected = selectedLabel,
          hasFavorites = hasFavorites,
          onLabelClick = { selectedLabel = if (selectedLabel == it.labelId) null else it.labelId },
          onFavoritesClick = {
            selectedLabel = if (selectedLabel == FAVORITES_LABEL_ID) null else FAVORITES_LABEL_ID
          },
          onEdit = { onViewLabels() },
        )
      }

      cardsSorted?.let {
        CardsListComponent(
          cards = it,
          isFiltered = selectedLabel != null,
          listState = listState,
          onCardClicked = { card ->
            onShowCard(card)
            showCardSheet = card
          },
          onCardLongPressed = { showCardOptionSheet = it },
          onCardCreate = { showCardCreateSheet = true },
        )
      }

      showCardSheet?.let {
        ModalBottomSheet(
          modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.statusBars),
          sheetState = cardSheetState,
          onDismissRequest = { showCardSheet = null },
        ) {
          ViewCardSheet(it)
        }
      }

      showCardImportSheet?.let {
        ModalBottomSheet(
          sheetState = cardImportSheetState,
          dragHandle = {},
          onDismissRequest = { DeeplinkService.clearDeeplink() },
        ) {
          ImportCardSheet(
            card = it,
            isUpdate = existingCardToUpdate != null,
            onImport = { onImportCard(it, existingCardToUpdate) },
          )
        }
      }

      showCardShareSheet?.let {
        ModalBottomSheet(
          modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.statusBars),
          sheetState = cardShareSheetState,
          onDismissRequest = {
            showCardShareSheet = null
            ReviewService.sendReviewRequest()
          },
        ) {
          ShareCardSheet(it)
        }
      }

      showCardOptionSheet?.let {
        ModalBottomSheet(
          sheetState = cardOptionSheetState,
          dragHandle = {},
          onDismissRequest = { showCardOptionSheet = null },
        ) {
          OptionSheet(
            Option(
              label = stringResource(R.string.card_edit),
              icon = R.drawable.edit_solid,
              onClick = {
                onEditCard(it)
                showCardOptionSheet = null
              },
            ),
            Option(
              label = stringResource(R.string.card_share),
              icon = R.drawable.share_solid,
              onClick = {
                showCardShareSheet = it
                showCardOptionSheet = null
                ReviewService.prepareReviewRequest()
              },
            ),
            Option(
              label =
                if (it.isFavorite) stringResource(R.string.card_favorite_remove)
                else stringResource(R.string.card_favorite_add),
              icon =
                if (it.isFavorite) R.drawable.heart_minus_solid else R.drawable.heart_plus_solid,
              onClick = {
                onToggleFavorite(it)
                showCardOptionSheet = null
              },
            ),
            Option(
              label = stringResource(R.string.shortcut_pin_to_home),
              icon = R.drawable.keep_solid,
              onClick = {
                onPinShortcut(it)
                showCardOptionSheet = null
              },
            ),
            Option(
              label = stringResource(R.string.card_delete_title),
              icon = R.drawable.delete_solid,
              onClick = {
                openDeleteDialog = it
                showCardOptionSheet = null
              },
            ),
          ) {
            val color by remember { mutableStateOf(Color(it.color)) }
            val isLightColor by remember { derivedStateOf { isLightColor(color) } }

            OptionSheetInfo(
              backgroundColor = color,
              iconTint = if (isLightColor) Color.Black else Color.White,
              icon = R.drawable.credit_card,
              title = it.storeName,
              subtitle = it.cardNumber,
            )
          }
        }
      }

      openDeleteDialog?.let {
        ConfirmDialog(
          onDismissRequest = { openDeleteDialog = null },
          onConfirmation = {
            onDeleteCard(it)
            openDeleteDialog = null
          },
          dialogTitle = stringResource(R.string.card_delete_title),
          dialogText = stringResource(R.string.card_delete_description),
          confirmText = stringResource(R.string.common_delete),
        )
      }

      if (showBarcodeScanner) {
        BarcodeScanner(
          onBarcodeDetected = { barcode ->
            onCreateCard(
              barcode.rawValue ?: barcode.displayValue ?: "",
              mapBarcodeFormat(barcode.format),
            )
            showBarcodeScanner = false
          },
          onCancel = { showBarcodeScanner = false },
        )
      }

      if (showPkpassPicker) {
        PkpassFilePicker(
          onFileRead = { content ->
            val deeplink = parsePkpass(content)
            if (deeplink != null) {
              DeeplinkService.deeplinkReceived(deeplink)
            }

            showPkpassPicker = false
          },
          onCancel = { showPkpassPicker = false },
        )
      }
    }
  }
}

@Preview(showSystemUi = true)
@Preview(device = "id:pixel_tablet", showSystemUi = true)
@Composable
fun PreviewCardListScreenComponent() {
  CardListScreenComponent(
    cardsFlow = flowOf(listOf(EXAMPLE_CARD_WITH_LABELS)),
    labelsFlow = flowOf(EXAMPLE_LABEL_LIST),
    sortByFlow = flowOf(SortAttribute.INTELLIGENT),
    onCreateCard = { _, _ -> },
    onImportCard = { _, _ -> },
    onEditCard = {},
    onShowCard = {},
    onPinShortcut = {},
    onDeleteCard = {},
    onViewLabels = {},
    onSortChange = {},
    onToggleFavorite = {},
    onShowAbout = {},
  )
}

@Preview(showSystemUi = true)
@Preview(device = "id:pixel_tablet", showSystemUi = true)
@Composable
fun PreviewCardListScreenComponentEmpty() {
  CardListScreenComponent(
    cardsFlow = flowOf(emptyList()),
    labelsFlow = flowOf(emptyList()),
    sortByFlow = flowOf(SortAttribute.INTELLIGENT),
    onCreateCard = { _, _ -> },
    onImportCard = { _, _ -> },
    onEditCard = {},
    onShowCard = {},
    onPinShortcut = {},
    onDeleteCard = {},
    onViewLabels = {},
    onSortChange = {},
    onToggleFavorite = {},
    onShowAbout = {},
  )
}
