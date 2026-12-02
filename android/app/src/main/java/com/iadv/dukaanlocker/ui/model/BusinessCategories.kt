package com.iadv.dukaanlocker.ui.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hardware
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalMall
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SetMeal
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Single source of truth for business category names, their carousel icon and
 * accent colour.
 *
 * Display order matters: the home carousel renders [featured] as-is and the
 * Add Business picker renders [all] as-is.
 */
object BusinessCategories {

    const val BEAUTY_AND_PERSONAL_CARE = "Beauty, Salon & Personal Care"
    const val MARRIAGE_BANQUET_EVENTS = "Marriage, Banquet & Event Services"
    const val CORPORATE_OFFICES = "Corporate Offices & Commercial Establishments"
    const val BANKING_FINANCE_INSURANCE = "Banking, Finance & Insurance"
    const val PROFESSIONAL_CONSULTANCY = "Professional & Consultancy Services"
    const val CONTRACTORS_BUILDERS = "Contractors, Builders & Developers"
    const val LABOUR_SECURITY_MANPOWER = "Labour, Security & Manpower Services"
    const val COURIER_LOGISTICS = "Courier, Logistics & Warehousing"
    const val EDUCATION_TRAINING = "Education & Training"
    const val NGO_RESEARCH = "NGO, Welfare & Research Organisations"
    const val FOOD_RETAIL_GROCERY = "Food Retail & Grocery"
    const val FOOD_WHOLESALE_DISTRIBUTION = "Food Wholesale, Distribution & Supply"
    const val FOOD_MANUFACTURING = "Food Manufacturing & Processing"
    const val RESTAURANTS_HOTELS_CATERING = "Restaurants, Hotels & Catering"
    const val BAKERY_CONFECTIONERY = "Bakery, Sweets & Confectionery"
    const val BEVERAGES_DAIRY_WATER = "Beverages, Dairy & Packaged Water"
    const val MEAT_FISH_POULTRY = "Meat, Fish, Poultry & Livestock"
    const val FRUITS_VEGETABLES = "Fruits, Vegetables & Agricultural Produce"
    const val AGRICULTURE_INPUTS = "Agriculture Inputs & Allied Activities"
    const val GARMENTS_TEXTILE = "Garments, Textile & Tailoring"
    const val JEWELLERY_COSMETICS = "Jewellery, Cosmetics & Fashion Accessories"
    const val GENERAL_RETAIL = "General Retail & Variety Stores"
    const val STATIONERY_PRINTING = "Stationery, Books, Printing & Publishing"
    const val IT_SOFTWARE = "IT, Software & Digital Services"
    const val ELECTRONICS_TELECOM = "Electronics, Electrical & Telecom"
    const val REPAIR_MAINTENANCE = "Repair, Maintenance & Technical Services"
    const val HEALTHCARE_CLINICS = "Healthcare, Clinics & Diagnostics"
    const val PHARMACY_MEDICAL = "Pharmacy, Medicines & Medical Equipment"
    const val HOTELS_LODGING = "Hotels, Lodging & Hospitality"
    const val AUTOMOBILE_TRANSPORT = "Automobile, Transport & Travel"
    const val CONSTRUCTION_MATERIALS = "Construction Materials, Hardware & Industrial Goods"
    const val MANUFACTURING_INDUSTRIAL = "Manufacturing, Workshops & Industrial Activities"
    const val OTHERS = "Others"
    const val OTHER_NOT_LISTED = "Other (Not in the list)"

    /** Full catalogue shown in Add Business. */
    val all: List<String> = listOf(
        BEAUTY_AND_PERSONAL_CARE,
        MARRIAGE_BANQUET_EVENTS,
        CORPORATE_OFFICES,
        BANKING_FINANCE_INSURANCE,
        PROFESSIONAL_CONSULTANCY,
        CONTRACTORS_BUILDERS,
        LABOUR_SECURITY_MANPOWER,
        COURIER_LOGISTICS,
        EDUCATION_TRAINING,
        NGO_RESEARCH,
        FOOD_RETAIL_GROCERY,
        FOOD_WHOLESALE_DISTRIBUTION,
        FOOD_MANUFACTURING,
        RESTAURANTS_HOTELS_CATERING,
        BAKERY_CONFECTIONERY,
        BEVERAGES_DAIRY_WATER,
        MEAT_FISH_POULTRY,
        FRUITS_VEGETABLES,
        AGRICULTURE_INPUTS,
        GARMENTS_TEXTILE,
        JEWELLERY_COSMETICS,
        GENERAL_RETAIL,
        STATIONERY_PRINTING,
        IT_SOFTWARE,
        ELECTRONICS_TELECOM,
        REPAIR_MAINTENANCE,
        HEALTHCARE_CLINICS,
        PHARMACY_MEDICAL,
        HOTELS_LODGING,
        AUTOMOBILE_TRANSPORT,
        CONSTRUCTION_MATERIALS,
        MANUFACTURING_INDUSTRIAL,
        OTHER_NOT_LISTED
    )

    /**
     * Categories shown on the home carousel. Derived from [all] so every new
     * category appears there automatically; the catch-all is shown as the
     * shorter "Others" label.
     */
    val featured: List<String> = all.map { if (it == OTHER_NOT_LISTED) OTHERS else it }

    private data class Style(val icon: ImageVector, val accent: Color)

    private val styles: Map<String, Style> = mapOf(
        BEAUTY_AND_PERSONAL_CARE to Style(Icons.Default.Face, Color(0xFFE91E63)),
        MARRIAGE_BANQUET_EVENTS to Style(Icons.Default.Celebration, Color(0xFFD81B60)),
        CORPORATE_OFFICES to Style(Icons.Default.Business, Color(0xFF455A64)),
        BANKING_FINANCE_INSURANCE to Style(Icons.Default.AccountBalance, Color(0xFF607D8B)),
        PROFESSIONAL_CONSULTANCY to Style(Icons.Default.Work, Color(0xFF7C3AED)),
        CONTRACTORS_BUILDERS to Style(Icons.Default.Construction, Color(0xFF37474F)),
        LABOUR_SECURITY_MANPOWER to Style(Icons.Default.Groups, Color(0xFF5D4037)),
        COURIER_LOGISTICS to Style(Icons.Default.LocalShipping, Color(0xFFF59E0B)),
        EDUCATION_TRAINING to Style(Icons.Default.School, Color(0xFF4CAF50)),
        NGO_RESEARCH to Style(Icons.Default.VolunteerActivism, Color(0xFF00897B)),
        FOOD_RETAIL_GROCERY to Style(Icons.Default.Store, Color(0xFF3F51B5)),
        FOOD_WHOLESALE_DISTRIBUTION to Style(Icons.Default.Inventory, Color(0xFF8D6E63)),
        FOOD_MANUFACTURING to Style(Icons.Default.Factory, Color(0xFFEF6C00)),
        RESTAURANTS_HOTELS_CATERING to Style(Icons.Default.Restaurant, Color(0xFF9C27B0)),
        BAKERY_CONFECTIONERY to Style(Icons.Default.Cake, Color(0xFFF06292)),
        BEVERAGES_DAIRY_WATER to Style(Icons.Default.LocalDrink, Color(0xFF26A69A)),
        MEAT_FISH_POULTRY to Style(Icons.Default.SetMeal, Color(0xFFC62828)),
        FRUITS_VEGETABLES to Style(Icons.Default.Eco, Color(0xFF7CB342)),
        AGRICULTURE_INPUTS to Style(Icons.Default.Agriculture, Color(0xFF558B2F)),
        GARMENTS_TEXTILE to Style(Icons.Default.Checkroom, Color(0xFF8BC34A)),
        JEWELLERY_COSMETICS to Style(Icons.Default.Diamond, Color(0xFFAB47BC)),
        GENERAL_RETAIL to Style(Icons.Default.LocalMall, Color(0xFFFB8C00)),
        STATIONERY_PRINTING to Style(Icons.Default.MenuBook, Color(0xFF6D4C41)),
        IT_SOFTWARE to Style(Icons.Default.Computer, Color(0xFFFF9800)),
        ELECTRONICS_TELECOM to Style(Icons.Default.DevicesOther, Color(0xFFFF5722)),
        REPAIR_MAINTENANCE to Style(Icons.Default.Build, Color(0xFF546E7A)),
        HEALTHCARE_CLINICS to Style(Icons.Default.LocalHospital, Color(0xFF2196F3)),
        PHARMACY_MEDICAL to Style(Icons.Default.Medication, Color(0xFF009688)),
        HOTELS_LODGING to Style(Icons.Default.Hotel, Color(0xFF00838F)),
        AUTOMOBILE_TRANSPORT to Style(Icons.Default.DirectionsCar, Color(0xFF795548)),
        CONSTRUCTION_MATERIALS to Style(Icons.Default.Hardware, Color(0xFF0F766E)),
        MANUFACTURING_INDUSTRIAL to Style(Icons.Default.PrecisionManufacturing, Color(0xFF6A1B9A)),
        OTHERS to Style(Icons.Default.MoreHoriz, Color(0xFF64748B)),
        OTHER_NOT_LISTED to Style(Icons.Default.MoreHoriz, Color(0xFF64748B))
    )

    fun iconFor(category: String): ImageVector =
        styles[category]?.icon ?: Icons.Default.Business

    fun accentFor(category: String): Color =
        styles[category]?.accent ?: Color(0xFF64748B)
}
