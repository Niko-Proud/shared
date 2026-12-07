package com.demoedu.campuscompass.data

/**
 * Shared service vocabulary for filters. Institution-specific names remain on the resource;
 * CLC, PLL, and tutoring centers can all use the same tutoring tag.
 */
enum class ResourceCategory(val tag: String, val label: String, vararg val terms: String) {
    TUTORING("tutoring", "Tutoring and learning", "academic support", "tutoring", "tutoring lab", "learning lab", "clc", "pll", "education center"),
    LIBRARY("library", "Libraries", "library", "libraries", "library / student support"),
    STUDENT_SUPPORT("student-support", "Student support", "student support", "support", "student services"),
    HEALTH("health", "Health and wellness", "health & wellness", "health", "health and wellness"),
    DINING("dining", "Dining", "dining", "food"),
    RECREATION("recreation", "Sports and recreation", "sports & recreation", "recreation"),
    STUDENT_LIFE("student-life", "Student life", "student life"),
    ACADEMIC("academic", "Academic buildings", "academic building"),
    LAB("laboratory", "Laboratories", "lab", "laboratory"),
    STUDY("study-space", "Study spaces", "study space"),
    ARTS("arts", "Arts and events", "arts & events"),
    ADMIN("administration", "Administration", "administration / services", "administration"),
    FACILITIES("facilities", "Campus services and facilities", "facilities", "technology support", "transportation"),
    HOUSING("housing", "Housing", "residence hall", "residential college", "housing"),
    SAFETY("public-safety", "Public safety", "public safety"),
    OTHER("other", "Other resources");
}

/** Unknown categories stay visible as Other until explicitly classified; names are not guessed. */
fun canonicalResourceTag(type: String): String {
    val term = type.trim().lowercase()
    return ResourceCategory.entries.firstOrNull { it.tag == term || it.terms.contains(term) }?.tag
        ?: ResourceCategory.OTHER.tag
}

fun resourceTagLabel(tag: String): String =
    ResourceCategory.entries.firstOrNull { it.tag == tag }?.label ?: ResourceCategory.OTHER.label
