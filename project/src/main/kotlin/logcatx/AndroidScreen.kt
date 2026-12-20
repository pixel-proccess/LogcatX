package logcatx

import java.io.DataOutputStream

internal data class ScreenPoint(val x: Int, val y: Int)

internal data class ScreenSize(val width: Int, val height: Int) {
    fun map(x: Float, y: Float, viewWidth: Int, viewHeight: Int): ScreenPoint? {
        if (x < 0 || y < 0 || x >= viewWidth || y >= viewHeight) return null
        return ScreenPoint(
            (x * width / viewWidth).toInt().coerceAtMost(width - 1),
            (y * height / viewHeight).toInt().coerceAtMost(height - 1),
        )
    }
}

internal sealed interface ScreenInput {
    enum class Key(val code: Int) : ScreenInput { BACK(4), HOME(3), RECENTS(187) }
    enum class Action(val code: Int) { DOWN(0), UP(1), MOVE(2), CANCEL(3) }
    data class Touch(val action: Action, val point: ScreenPoint, val size: ScreenSize) : ScreenInput
}

// scrcpy 5.1 control messages use big-endian fields and pointer -2 for a single finger.
internal fun DataOutputStream.writeInput(input: ScreenInput) {
    when (input) {
        is ScreenInput.Key -> for (action in 0..1) {
            writeByte(0)
            writeByte(action)
            writeInt(input.code)
            writeLong(0)
        }
        is ScreenInput.Touch -> {
            writeByte(2)
            writeByte(input.action.code)
            writeLong(-2L)
            writeInt(input.point.x)
            writeInt(input.point.y)
            writeShort(input.size.width)
            writeShort(input.size.height)
            writeShort(if (input.action == ScreenInput.Action.UP || input.action == ScreenInput.Action.CANCEL) 0 else 65535)
            writeLong(0)
        }
    }
}
