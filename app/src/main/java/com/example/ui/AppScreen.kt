package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.PriceChange
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.PriceChange
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppScreen(
    val routeId: String,
    val titleBn: String,
    val shortTitleBn: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    DASHBOARD("dashboard", "ড্যাশবোর্ড", "ড্যাশবোর্ড", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    DAILY_SALES("daily_sales", "বিক্রির হিসাব", "বিক্রি", Icons.Rounded.PointOfSale, Icons.Outlined.PointOfSale),
    CLIENTS("clients", "ক্লায়েন্ট", "ক্লায়েন্ট", Icons.Rounded.Groups, Icons.Outlined.Groups),
    CLIENT_PAYMENT("client_payment", "ক্লায়েন্ট পেমেন্ট", "টাকা জমা", Icons.Rounded.Payments, Icons.Outlined.Payments),
    COMPANY_PURCHASE("company_purchase", "কোম্পানি ক্রয়", "ক্রয়", Icons.Rounded.LocalShipping, Icons.Outlined.LocalShipping),
    COMPANY_PAYMENT("company_payment", "কোম্পানি পেমেন্ট", "পরিশোধ", Icons.Rounded.AttachMoney, Icons.Outlined.AttachMoney),
    STOCK("stock", "ডিমের স্টক", "স্টক", Icons.Rounded.Inventory2, Icons.Outlined.Inventory2),
    PRICE_SETTINGS("price_settings", "দাম নির্ধারণ", "দাম", Icons.Rounded.PriceChange, Icons.Outlined.PriceChange),
    PROFIT_LOSS("profit_loss", "লাভ-ক্ষতি", "লাভ-ক্ষতি", Icons.Rounded.Analytics, Icons.Outlined.Analytics),
    REPORTS("reports", "রিপোর্ট", "রিপোর্ট", Icons.Rounded.Assessment, Icons.Outlined.Assessment),
    BACKUP("backup", "ব্যাকআপ ও রিস্টোর", "ব্যাকআপ", Icons.Rounded.Backup, Icons.Outlined.Backup),
    SETTINGS("settings", "সেটিংস", "সেটিংস", Icons.Rounded.Settings, Icons.Outlined.Settings),
    MORE_HUB("more_hub", "সব মেনু", "আরও", Icons.Rounded.Menu, Icons.Outlined.Menu);

    companion object {
        val drawerMenus = listOf(
            DASHBOARD,
            DAILY_SALES,
            CLIENTS,
            CLIENT_PAYMENT,
            COMPANY_PURCHASE,
            COMPANY_PAYMENT,
            STOCK,
            PRICE_SETTINGS,
            PROFIT_LOSS,
            REPORTS,
            BACKUP,
            SETTINGS,
        )

        val bottomBarTabs = listOf(
            DASHBOARD,
            DAILY_SALES,
            CLIENTS,
            STOCK,
            MORE_HUB,
        )
    }
}
