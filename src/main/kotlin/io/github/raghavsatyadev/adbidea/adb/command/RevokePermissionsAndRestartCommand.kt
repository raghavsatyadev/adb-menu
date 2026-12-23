package io.github.raghavsatyadev.adbidea.adb.command

class RevokePermissionsAndRestartCommand :
    CommandList(true, RevokePermissionsCommand(), StartDefaultActivityCommand(false))
