package dev.shortsreelsblocker.android

import android.view.accessibility.AccessibilityNodeInfo
import dev.shortsreelsblocker.core.UiNode

class AndroidUiNode(private val n: AccessibilityNodeInfo) : UiNode {
    override val viewId: String? get() = n.viewIdResourceName
    override val text: CharSequence? get() = n.text
    override val contentDescription: CharSequence? get() = n.contentDescription
    override val isSelected: Boolean get() = n.isSelected
    override val childCount: Int get() = n.childCount
    override fun child(i: Int): UiNode? = n.getChild(i)?.let { AndroidUiNode(it) }
}
