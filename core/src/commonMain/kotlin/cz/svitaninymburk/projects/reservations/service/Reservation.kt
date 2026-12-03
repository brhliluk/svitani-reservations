package cz.svitaninymburk.projects.reservations.service

import arrow.core.Either
import cz.svitaninymburk.projects.reservations.error.ReservationError
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmationView
import cz.svitaninymburk.projects.reservations.reservation.CancellationResult
import cz.svitaninymburk.projects.reservations.reservation.ClaimResult
import cz.svitaninymburk.projects.reservations.reservation.CreateInstanceReservationRequest
import cz.svitaninymburk.projects.reservations.reservation.CreateSeriesReservationRequest
import cz.svitaninymburk.projects.reservations.reservation.MyReservationListItem
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.ReservationDetail
import cz.svitaninymburk.projects.reservations.reservation.SeriesLessonsView
import cz.svitaninymburk.projects.reservations.wallet.WalletInfo
import dev.kilua.rpc.annotations.RpcService
import kotlin.uuid.Uuid


@RpcService
interface ReservationServiceInterface {
    suspend fun get(id: Uuid): Either<ReservationError.Get, Reservation>
    suspend fun getDetail(id: Uuid): Either<ReservationError.GetDetail, ReservationDetail>

    /**
     * Termíny kurzu pro odhlašovací UI. Chodí i bez přihlášení — rezervaci bez účtu
     * chrání jen znalost UUID, registrovanou její majitel.
     */
    suspend fun getSeriesLessons(reservationId: Uuid): Either<ReservationError.GetDetail, SeriesLessonsView>
    suspend fun reserveInstance(request: CreateInstanceReservationRequest, userId: Uuid?): Either<ReservationError.CreateReservation, Reservation>
    suspend fun reserveSeries(request: CreateSeriesReservationRequest, userId: Uuid?): Either<ReservationError.CreateReservation, Reservation>
    suspend fun joinWaitlistInstance(request: CreateInstanceReservationRequest, userId: Uuid?): Either<ReservationError.CreateReservation, Reservation>
    suspend fun joinWaitlistSeries(request: CreateSeriesReservationRequest, userId: Uuid?): Either<ReservationError.CreateReservation, Reservation>
    suspend fun cancelReservation(
        reservationId: Uuid,
        instanceId: Uuid? = null,
        walletCode: String? = null,
        force: Boolean = false,
        /**
         * Jen pro admina a jen u rozběhnutého kurzu: kolik se vrátí do peněženky.
         * Tam je povinná (jinak RefundAmountRequired), jinde se ignoruje.
         */
        refundAmount: Double? = null,
        /**
         * Jen pro admina: vrátit kredit i po uzávěrce storna (18:00 den předem) —
         * za lekci kurzu jako u včasné omluvenky, u rezervace celou vratku.
         * Zákazníkovi server příznak ignoruje.
         */
        ignoreDeadline: Boolean = false,
    ): Either<ReservationError.CancelReservation, CancellationResult>
    suspend fun getWalletInfo(code: String, email: String): Either<ReservationError.GetWalletInfo, WalletInfo>

    /**
     * Uplatní potvrzovací odkaz z mailu a připíše rezervace bez účtu k účtu, kterému
     * odkaz patří.
     *
     * Záměrně bez tvrdé autentizace: odkaz se otevírá z mailu, často v prohlížeči nebo
     * na zařízení bez session. Průkazem je token doručený do schránky účtu — a jeho
     * jediný možný efekt je ten, který si majitel účtu sám vyžádal.
     */
    suspend fun confirmReservationClaim(token: String): Either<ReservationError.ConfirmClaim, ClaimResult>

    /**
     * Stránka poskytovatele (chůvy) z odkazu v mailu: co má potvrdit a jak to zatím je.
     * Bez přihlášení — průkazem je odkaz doručený do její schránky. Jen čte.
     */
    suspend fun getProviderConfirmation(token: String): Either<ReservationError.ProviderConfirmationLink, ProviderConfirmationView>

    /**
     * Chůva rezervaci potvrdila ([accept]), nebo dala „Nemůžu“. Když už je rozhodnuto,
     * nic se nemění a vrátí se aktuální stav.
     */
    suspend fun respondToProviderConfirmation(token: String, accept: Boolean): Either<ReservationError.ProviderConfirmationLink, ProviderConfirmationView>
}

@RpcService
interface AuthenticatedReservationServiceInterface {
    suspend fun getReservations(userId: Uuid): Either<ReservationError.GetAll, List<MyReservationListItem>>

    /**
     * Připíše rezervaci bez účtu volajícímu, když sedí kontaktní e-mail.
     * Identita se bere z JWT, ne z parametru — přivlastnit jde jen sobě.
     */
    suspend fun claimReservation(reservationId: Uuid): Either<ReservationError.ClaimReservation, Unit>

    /**
     * Kolik rezervací bez účtu je vedeno na e-mail přihlášeného.
     *
     * Jen počet — adresu volající při registraci nijak neprokázal, takže názvy akcí
     * a termíny cizích rezervací mu ven jít nesmí. Výpis je až v potvrzovacím mailu.
     */
    suspend fun countClaimableReservations(): Either<ReservationError.GetAll, Int>

    /** Pošle na adresu účtu potvrzovací odkaz. Vrací, kolika rezervací se týká. */
    suspend fun requestReservationClaim(): Either<ReservationError.RequestClaim, Int>
}
