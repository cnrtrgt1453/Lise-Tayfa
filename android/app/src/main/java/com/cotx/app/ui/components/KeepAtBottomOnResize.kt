package com.cotx.app.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow

/**
 * Sohbet listeleri için: liste kısalınca (ör. klavye açılınca) en alttaysak en alttaki mesajı
 * görünür tutar. Kullanıcı yukarı kaydırıp eski mesajlara bakıyorsa dokunmaz.
 */
@Composable
fun KeepAtBottomOnResize(listState: LazyListState) {
    LaunchedEffect(listState) {
        var lastHeight = -1
        var wasAtBottom = true
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            val atBottom = last == null || (last.index == info.totalItemsCount - 1 &&
                last.offset + last.size <= info.viewportEndOffset + 4)
            Triple(info.viewportSize.height, info.totalItemsCount, atBottom)
        }.collect { (height, count, atBottom) ->
            if (lastHeight > 0 && height < lastHeight && wasAtBottom && count > 0) {
                listState.scrollToItem(count - 1, Int.MAX_VALUE / 2)
                wasAtBottom = true
            } else {
                wasAtBottom = atBottom
            }
            lastHeight = height
        }
    }
}
