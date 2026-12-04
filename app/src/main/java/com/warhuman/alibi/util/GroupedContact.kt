package com.warhuman.alibi.util

data class GroupedContact(
    val name: String,
    val numbers: List<String>,
    val contactId: Long? = null
)
