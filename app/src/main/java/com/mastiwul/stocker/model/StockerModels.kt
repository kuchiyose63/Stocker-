package com.mastiwul.stocker.model

enum class PartyType {
    SALES,
    NON_SALES
}

data class StockItem(
    val id: String,
    val code: String,
    val name: String,
    val baseUnit: String = "pcs",
    val packUnit: String = "lusin",
    val unitsPerPack: Int = 12,
    val defaultPrice: Long = 0L,
    val minStockAlert: Int = 10
)

data class PartyAccount(
    val id: String,
    val code: String = "",
    val name: String,
    val type: PartyType = PartyType.SALES,
    val phone: String = "",
    val note: String = ""
)

data class StockInEntry(
    val id: String,
    val date: String,
    val itemId: String,
    val qtyBase: Int,
    val note: String = "",
    val photoPath: String = ""
)

data class PickupEntry(
    val id: String,
    val date: String,
    val partyId: String,
    val itemId: String,
    val qtyPack: Int,
    val qtyBase: Int,
    val unitPrice: Long,
    val totalBill: Long,
    val note: String = "",
    val photoPath: String = ""
)

data class DepositEntry(
    val id: String,
    val date: String,
    val partyId: String,
    val itemId: String = "",
    val amount: Long,
    val equivalentBaseUnits: Double = 0.0,
    val note: String = "",
    val photoPath: String = ""
)

data class ReturnEntry(
    val id: String,
    val date: String,
    val partyId: String,
    val itemId: String,
    val qtyBase: Int,
    val unitPrice: Long,
    val totalDeduction: Long,
    val note: String = "",
    val photoPath: String = ""
)

data class ItemBalanceSummary(
    val item: StockItem,
    val totalStockIn: Int,
    val totalPickedUp: Int,
    val totalReturned: Int,
    val warehouseStock: Int,
    val warehouseValue: Long,
    val distributedStock: Int
)

data class PartyBalanceSummary(
    val party: PartyAccount,
    val totalPickedUnits: Int,
    val totalDepositedUnits: Double,
    val totalReturnedUnits: Int,
    val remainingUnitsHeld: Double,
    val grossBill: Long,
    val returnDeduction: Long,
    val netBill: Long,
    val totalDeposit: Long,
    val remainingDebt: Long,
    val statusLabel: String
)

data class TransactionLedgerRow(
    val entryId: String,
    val kind: String,
    val date: String,
    val partyCode: String,
    val partyName: String,
    val itemCode: String,
    val itemName: String,
    val pcsText: String,
    val paidAmount: Long,
    val remainingCustomerStockText: String,
    val remainingCustomerDebt: Long,
    val isCustomerTx: Boolean,
    val detailTitle: String,
    val detailText: String,
    val photoPath: String
)
