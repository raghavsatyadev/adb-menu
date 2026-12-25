package io.github.raghavsatyadev.adbidea.ui

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import io.github.raghavsatyadev.adbidea.ObjectGraph
import io.github.raghavsatyadev.adbidea.action.ForgetDevicesAction
import java.awt.BasicStroke
import java.awt.Component
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.JSeparator
import javax.swing.SwingConstants
import javax.swing.SwingUtilities

/** "ADB Menu" tool window: one button per ADB Menu action, so commands are a single click away. */
class AdbToolWindowFactory : ToolWindowFactory, DumbAware {

  override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
    val panel = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      border = JBUI.Borders.empty(8)
    }
    val cleanupCallbacks = mutableListOf<() -> Unit>()
    val useSameDevicesHelper = project.getService(ObjectGraph::class.java).useSameDevicesHelper
    for (action in menuActions()) {
      if (action is Separator) {
        panel.add(Box.createVerticalStrut(JBUI.scale(4)))
        panel.add(JSeparator().apply { maximumSize = Dimension(Int.MAX_VALUE, JBUI.scale(2)) })
        panel.add(Box.createVerticalStrut(JBUI.scale(4)))
      } else {
        val button = actionButton(action)
        if (action is ForgetDevicesAction || ActionManager.getInstance().getId(action) == FORGET_DEVICES_ID) {
          button.isEnabled = useSameDevicesHelper.previouslyConnectedDevices != null
          cleanupCallbacks.add(
            useSameDevicesHelper.addChangeListener {
              SwingUtilities.invokeLater {
                button.isEnabled = useSameDevicesHelper.previouslyConnectedDevices != null
              }
            },
          )
        }
        panel.add(button)
        panel.add(Box.createVerticalStrut(JBUI.scale(2)))
      }
    }
    val content =
      toolWindow.contentManager.factory.createContent(JBScrollPane(panel), null, false)
    if (cleanupCallbacks.isNotEmpty()) {
      Disposer.register(content) { cleanupCallbacks.forEach { it() } }
    }
    toolWindow.contentManager.addContent(content)
  }

  /** Children of the `AdbMenu` group, resolved from stubs, without the popup launcher or edge separators. */
  private fun menuActions(): List<AnAction> {
    val manager = ActionManager.getInstance()
    val group = manager.getAction(MENU_GROUP_ID) as? DefaultActionGroup ?: return emptyList()
    return group.getChildren(manager)
      .filter { manager.getId(it) != QUICK_LIST_ID }
      .dropWhile { it is Separator }
      .dropLastWhile { it is Separator }
  }

  private fun actionButton(action: AnAction): JButton {
    val presentation = action.templatePresentation
    return FlatActionButton(presentation.text, presentation.icon).apply {
      toolTipText = presentation.description
      horizontalAlignment = SwingConstants.LEFT
      iconTextGap = JBUI.scale(8)
      alignmentX = Component.LEFT_ALIGNMENT
      isBorderPainted = false
      isContentAreaFilled = false
      isOpaque = false
      isFocusPainted = false
      isRolloverEnabled = true
      border = JBUI.Borders.empty(6, 10)
      maximumSize = Dimension(Int.MAX_VALUE, JBUI.scale(34))
      addActionListener {
        ActionManager.getInstance()
          .tryToExecute(action, null, this, ActionPlaces.TOOLWINDOW_CONTENT, true)
      }
    }
  }

  /** Borderless button with theme-matched hover, press, and focus feedback in New UI / Islands themes. */
  private class FlatActionButton(text: String?, icon: javax.swing.Icon?) : JButton(text, icon) {
    override fun paintComponent(g: Graphics) {
      val bg =
        when {
          !isEnabled -> null
          model.isArmed && model.isPressed -> JBUI.CurrentTheme.ActionButton.pressedBackground()
          model.isRollover -> JBUI.CurrentTheme.ActionButton.hoverBackground()
          else -> null
        }
      val showFocus = isEnabled && isFocusOwner
      if (bg != null || showFocus) {
        val g2 = g.create() as Graphics2D
        try {
          g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
          val arc = JBUI.scale(6)
          if (bg != null) {
            g2.color = bg
            g2.fillRoundRect(0, 0, width, height, arc, arc)
          }
          if (showFocus) {
            val strokeWidth = JBUI.scale(1).toFloat().coerceAtLeast(1f)
            g2.color = JBUI.CurrentTheme.Focus.focusColor()
            g2.stroke = BasicStroke(strokeWidth)
            val inset = (strokeWidth / 2f).toInt() + 1
            g2.drawRoundRect(inset, inset, width - inset * 2 - 1, height - inset * 2 - 1, arc, arc)
          }
        } finally {
          g2.dispose()
        }
      }
      super.paintComponent(g)
    }
  }

  private companion object {
    const val MENU_GROUP_ID = "AdbMenu"
    const val QUICK_LIST_ID = "io.github.raghavsatyadev.adbidea.action.AdbIdeaQuickList"
    const val FORGET_DEVICES_ID = "io.github.raghavsatyadev.adbidea.action.ForgetDevicesAction"
  }
}
