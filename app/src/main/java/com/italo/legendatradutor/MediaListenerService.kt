package com.italo.legendatradutor

import android.service.notification.NotificationListenerService

/**
 * Não lê nenhuma notificação. Existe só porque o Android exige este serviço
 * para um app poder controlar o player de outro (pausar, voltar 5s).
 */
class MediaListenerService : NotificationListenerService()
