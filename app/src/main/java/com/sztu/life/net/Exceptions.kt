package com.sztu.life.net

import java.io.IOException

/** The server redirected to the login page (or returned the login form). */
class SessionExpiredException(message: String = "登录状态已过期") : IOException(message)

/** The page was reachable but did not contain the expected timetable/campus-card data. */
class PageParseException(message: String) : IOException(message)
