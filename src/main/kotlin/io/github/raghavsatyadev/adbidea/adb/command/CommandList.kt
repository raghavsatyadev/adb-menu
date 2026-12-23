package io.github.raghavsatyadev.adbidea.adb.command

open class CommandList(private val continueOnFailure: Boolean, vararg commands: Command) : Command {

    constructor(vararg commands: Command) : this(false, *commands)

    private val commands = listOf(*commands)

    override fun run(context: CommandContext): Boolean {
        var allSucceeded = true
        for (command in commands) {
            if (!command.run(context)) {
                if (!continueOnFailure) {
                    return false
                }
                allSucceeded = false
            }
        }
        return allSucceeded
    }
}
