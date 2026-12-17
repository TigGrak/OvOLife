package com.ovolife.app.data.repository

interface SettingsRepository {
    var uiMode: String
    var checkUpdate: Boolean
    var updateChannel: Int
    var checkPrerelease: Boolean
    var themeMode: Int
    var miuixMonet: Boolean
    var miuixPureBlack: Boolean
    var keyColor: Int
    var colorStyle: String
    var colorSpec: String
    var enablePredictiveBack: Boolean
    var enableSwipeDismiss: Boolean
    var pagerInterceptionMode: Int
    var enableBlur: Boolean
    var enableFloatingBottomBar: Boolean
    var enableFloatingBottomBarBlur: Boolean
    var navigationRailExpanded: Boolean
    var pageScale: Float
}



