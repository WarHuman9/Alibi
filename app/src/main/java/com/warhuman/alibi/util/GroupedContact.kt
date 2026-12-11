package com.warhuman.alibi.util


/** Will delegate more task to it later in the future, when contact labeling is enhanced */

data class GroupedContact(
    val name: String,
    val numbers: List<String>,
    val contactId: Long? = null
)
