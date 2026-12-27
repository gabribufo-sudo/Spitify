export type DesktopLocale = "it" | "en" | "es" | "fr" | "de" | "pt" | "ru" | "tr" | "ar" | "hi" | "id" | "ja" | "ko" | "vi" | "zh";

const DICT: Record<DesktopLocale, Record<string, string>> = {
  it: {
    chip_all: "Tutti", chip_music: "Musica", chip_podcasts: "Podcast", chip_friends: "Amici", chip_wrapped: "Wrapped",
    wrapped_party: "Wrapped Party", wrapped_top_songs: "Top brani {year}", wrapped_in_music: "Il {year} in musica", wrapped_your_wrapped: "{year} Il tuo Wrapped",
    wrapped_sub: "Rivivi il tuo anno su Spitify.", wrapped_cta: "Andiamo!", wrapped_for_you: "Solo per te",
    friends_title: "Amicizie", friends_add: "Aggiungi amico", friends_select: "Seleziona", friends_done: "Fatto",
    friends_empty: "Aggiungi amici tramite nome utente, email o link diretto per avviare Jam e Wrapped Party.",
    friends_search_hint: "@utente, nome@email.com o spitify://friend?...",
    friends_share_link: "Condividi link amicizia", friends_link_copied: "Link amicizia copiato!",
    friends_start_jam: "Avvia Jam", friends_start_party: "Avvia Wrapped Party",
    party_welcome_sub: "Sfida i tuoi amici e metti a confronto i vostri ascolti del {year}.",
    party_host_btn: "Organizza un party", party_your_parties: "I tuoi party",
    party_you_are_host: "Sei tu l'organizzatore!", party_cancel: "Annulla", party_lets_go: "Andiamo",
    party_invite_friends: "Invita amici", party_start_compare: "Inizia confronto",
    party_filter_play: "Gioca", party_filter_recap: "Vedi il riepilogo", party_ended: "Terminato",
    party_finish: "Termina party", party_empty_parties: "Nessun party ancora. Organizza un Wrapped Party per sfidare i tuoi amici.",
    party_sub: "Metti a confronto il vostro anno in musica", party_affinity: "Affinità musicale",
    party_common_artists: "Artisti in comune", party_common_tracks: "Brani in comune",
    party_none_common: "Condividi il link amicizia con le tue statistiche per scoprire più match.",
    party_share: "Condividi Wrapped Party", party_no_friends: "Aggiungi amici in Amicizie per completare il podio.",
    jam_invite_friends: "Invita da Amicizie", jam_invite: "Invita",
    jam_join: "Unisciti", jam_create: "Crea Stanza", jam_paste: "Incolla", jam_share: "Condividi Link", jam_copy: "Copia Link",
    volume_mixer: "Regolatore Volume", reset: "Ripristina", score: "Spartito",
    measures: "Misure", tap_tempo: "TAP TEMPO", start_metro: "AVVIA METRONOMO", stop_metro: "FERMA METRONOMO",
  },
  en: {
    chip_all: "All", chip_music: "Music", chip_podcasts: "Podcasts", chip_friends: "Friends", chip_wrapped: "Wrapped",
    wrapped_party: "Wrapped Party", wrapped_top_songs: "Top Songs {year}", wrapped_in_music: "{year} in Music", wrapped_your_wrapped: "{year} Your Wrapped",
    wrapped_sub: "Relive your year on Spitify.", wrapped_cta: "Let's go!", wrapped_for_you: "Made for you",
    friends_title: "Friends", friends_add: "Add Friend", friends_select: "Select", friends_done: "Done",
    friends_empty: "Add friends via username, email or direct invite link to start Jam and Wrapped Party.",
    friends_search_hint: "@username, name@email.com or spitify://friend?...",
    friends_share_link: "Share friend link", friends_link_copied: "Friend link copied!",
    friends_start_jam: "Start Jam", friends_start_party: "Start Wrapped Party",
    party_welcome_sub: "Challenge your friends and compare your {year} listening.",
    party_host_btn: "Host a party", party_your_parties: "Your parties",
    party_you_are_host: "You are the host!", party_cancel: "Cancel", party_lets_go: "Let's go",
    party_invite_friends: "Invite friends", party_start_compare: "Start comparison",
    party_filter_play: "Play", party_filter_recap: "View recap", party_ended: "Ended",
    party_finish: "End party", party_empty_parties: "No parties yet. Host a Wrapped Party to challenge your friends.",
    party_sub: "Compare your year in music", party_affinity: "Music Affinity",
    party_common_artists: "Artists in common", party_common_tracks: "Songs in common",
    party_none_common: "Share friend links with stats to unlock more matches.",
    party_share: "Share Wrapped Party", party_no_friends: "Add friends in Friends to fill the podium.",
    jam_invite_friends: "Invite from Friends", jam_invite: "Invite",
    jam_join: "Join", jam_create: "Create Room", jam_paste: "Paste", jam_share: "Share Link", jam_copy: "Copy Link",
    volume_mixer: "Volume Mixer", reset: "Reset", score: "Score",
    measures: "Measures", tap_tempo: "TAP TEMPO", start_metro: "START METRONOME", stop_metro: "STOP METRONOME",
  },
  es: { chip_all: "Todos", chip_music: "Música", chip_podcasts: "Podcasts", chip_friends: "Amigos", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "Top canciones {year}", wrapped_in_music: "{year} en música", wrapped_your_wrapped: "{year} Tu Wrapped", wrapped_sub: "Revive tu año en Spitify.", wrapped_cta: "¡Vamos!", wrapped_for_you: "Para ti", friends_title: "Amigos", friends_add: "Añadir amigo", friends_select: "Seleccionar", friends_done: "Listo", friends_empty: "Añade amigos con enlace, usuario o correo.", friends_start_jam: "Iniciar Jam", friends_start_party: "Iniciar Wrapped Party", friends_share_link: "Compartir enlace", party_affinity: "Afinidad musical", party_common_artists: "Artistas en común", party_common_tracks: "Canciones en común", party_share: "Compartir Wrapped Party", jam_join: "Unirse", jam_create: "Crear sala", jam_paste: "Pegar", jam_share: "Compartir enlace", jam_copy: "Copiar enlace", volume_mixer: "Mezclador", reset: "Restablecer", score: "Partitura", measures: "Compases", tap_tempo: "TAP TEMPO", start_metro: "INICIAR", stop_metro: "DETENER" },
  fr: { chip_all: "Tous", chip_music: "Musique", chip_podcasts: "Podcasts", chip_friends: "Amis", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "Top titres {year}", wrapped_in_music: "{year} en musique", wrapped_your_wrapped: "{year} Votre Wrapped", wrapped_sub: "Revivez votre année sur Spitify.", wrapped_cta: "Allons-y !", wrapped_for_you: "Pour vous", friends_title: "Amis", friends_add: "Ajouter un ami", friends_select: "Sélectionner", friends_done: "Terminé", friends_empty: "Ajoutez des amis par lien, pseudo ou e-mail.", friends_start_jam: "Lancer Jam", friends_start_party: "Lancer Wrapped Party", friends_share_link: "Partager le lien", party_affinity: "Affinité musicale", party_common_artists: "Artistes en commun", party_common_tracks: "Titres en commun", party_share: "Partager Wrapped Party", jam_join: "Rejoindre", jam_create: "Créer", jam_paste: "Coller", jam_share: "Partager le lien", jam_copy: "Copier le lien", volume_mixer: "Mixeur", reset: "Réinitialiser", score: "Partition", measures: "Mesures", tap_tempo: "TAP TEMPO", start_metro: "DÉMARRER", stop_metro: "ARRÊTER" },
  de: { chip_all: "Alle", chip_music: "Musik", chip_podcasts: "Podcasts", chip_friends: "Freunde", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "Top-Songs {year}", wrapped_in_music: "{year} in Musik", wrapped_your_wrapped: "{year} Dein Wrapped", wrapped_sub: "Erlebe dein Jahr auf Spitify.", wrapped_cta: "Los geht's!", wrapped_for_you: "Für dich", friends_title: "Freunde", friends_add: "Freund hinzufügen", friends_select: "Auswählen", friends_done: "Fertig", friends_empty: "Füge Freunde per Link, Name oder E-Mail hinzu.", friends_start_jam: "Jam starten", friends_start_party: "Wrapped Party starten", friends_share_link: "Freundeslink teilen", party_affinity: "Musikaffinität", party_common_artists: "Gemeinsame Künstler", party_common_tracks: "Gemeinsame Songs", party_share: "Wrapped Party teilen", jam_join: "Beitreten", jam_create: "Erstellen", jam_paste: "Einfügen", jam_share: "Link teilen", jam_copy: "Link kopieren", volume_mixer: "Lautstärkeregler", reset: "Zurücksetzen", score: "Noten", measures: "Takte", tap_tempo: "TAP TEMPO", start_metro: "STARTEN", stop_metro: "STOPPEN" },
  pt: { chip_all: "Todos", chip_music: "Música", chip_podcasts: "Podcasts", chip_friends: "Amigos", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "Top músicas {year}", wrapped_in_music: "{year} em música", wrapped_your_wrapped: "{year} Seu Wrapped", wrapped_sub: "Reviva seu ano no Spitify.", wrapped_cta: "Vamos!", wrapped_for_you: "Para você", friends_title: "Amigos", friends_add: "Adicionar amigo", friends_select: "Selecionar", friends_done: "Concluído", friends_empty: "Adicione amigos por link, usuário ou e-mail.", friends_start_jam: "Iniciar Jam", friends_start_party: "Iniciar Wrapped Party", friends_share_link: "Compartilhar link", party_affinity: "Afinidade musical", party_common_artists: "Artistas em comum", party_common_tracks: "Músicas em comum", party_share: "Compartilhar Wrapped Party", jam_join: "Entrar", jam_create: "Criar sala", jam_paste: "Colar", jam_share: "Compartilhar link", jam_copy: "Copiar link", volume_mixer: "Mixer", reset: "Redefinir", score: "Partitura", measures: "Compassos", tap_tempo: "TAP TEMPO", start_metro: "INICIAR", stop_metro: "PARAR" },
  ru: { chip_all: "Все", chip_music: "Музыка", chip_podcasts: "Подкасты", chip_friends: "Друзья", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "Топ {year}", wrapped_in_music: "{year} в музыке", wrapped_your_wrapped: "{year} Wrapped", wrapped_sub: "Вспомните год в Spitify.", wrapped_cta: "Поехали!", wrapped_for_you: "Для вас", jam_join: "Войти", jam_create: "Создать", jam_paste: "Вставить", jam_share: "Поделиться", jam_copy: "Копировать", volume_mixer: "Микшер", reset: "Сбросить", score: "Ноты", measures: "Такты", tap_tempo: "TAP TEMPO", start_metro: "СТАРТ", stop_metro: "СТОП" },
  tr: { chip_all: "Tümü", chip_music: "Müzik", chip_podcasts: "Podcast", chip_friends: "Arkadaşlar", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "En İyiler {year}", wrapped_in_music: "{year} Müzik", wrapped_your_wrapped: "{year} Wrapped", wrapped_sub: "Spitify yılını yeniden yaşa.", wrapped_cta: "Başla!", wrapped_for_you: "Senin için", jam_join: "Katıl", jam_create: "Oluştur", jam_paste: "Yapıştır", jam_share: "Paylaş", jam_copy: "Kopyala", volume_mixer: "Karıştırıcı", reset: "Sıfırla", score: "Nota", measures: "Ölçü", tap_tempo: "TAP TEMPO", start_metro: "BAŞLAT", stop_metro: "DURDUR" },
  ar: { chip_all: "الكل", chip_music: "موسيقى", chip_podcasts: "بودكاست", chip_friends: "الأصدقاء", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "الأفضل {year}", wrapped_in_music: "{year} في الموسيقى", wrapped_your_wrapped: "{year} Wrapped", wrapped_sub: "استعد عامك على Spitify.", wrapped_cta: "لنبدأ!", wrapped_for_you: "لك", jam_join: "انضم", jam_create: "إنشاء", jam_paste: "لصق", jam_share: "مشاركة", jam_copy: "نسخ", volume_mixer: "المازج", reset: "إعادة ضبط", score: "نوتة", measures: "موازين", tap_tempo: "TAP TEMPO", start_metro: "تشغيل", stop_metro: "إيقاف" },
  hi: { chip_all: "सभी", chip_music: "संगीत", chip_podcasts: "पॉडकास्ट", chip_friends: "दोस्त", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "शीर्ष गीत {year}", wrapped_in_music: "{year} संगीत में", wrapped_your_wrapped: "{year} आपका Wrapped", wrapped_sub: "Spitify पर अपना साल देखें।", wrapped_cta: "चलो!", wrapped_for_you: "आपके लिए", jam_join: "शामिल हों", jam_create: "बनाएं", jam_paste: "पेस्ट", jam_share: "शेयर करें", jam_copy: "कॉपी", volume_mixer: "मिक्सर", reset: "रीसेट", score: "नोट्स", measures: "मात्राएँ", tap_tempo: "TAP TEMPO", start_metro: "शुरू", stop_metro: "रोकें" },
  id: { chip_all: "Semua", chip_music: "Musik", chip_podcasts: "Podcast", chip_friends: "Teman", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "Lagu Teratas {year}", wrapped_in_music: "{year} Musik", wrapped_your_wrapped: "{year} Wrapped", wrapped_sub: "Lihat kembali tahunmu di Spitify.", wrapped_cta: "Ayo!", wrapped_for_you: "Untukmu", jam_join: "Gabung", jam_create: "Buat Ruang", jam_paste: "Tempel", jam_share: "Bagikan", jam_copy: "Salin", volume_mixer: "Mixer", reset: "Reset", score: "Partitur", measures: "Birama", tap_tempo: "TAP TEMPO", start_metro: "MULAI", stop_metro: "BERHENTI" },
  ja: { chip_all: "すべて", chip_music: "ミュージック", chip_podcasts: "ポッドキャスト", chip_friends: "フレンド", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "トップ {year}", wrapped_in_music: "{year} 音楽", wrapped_your_wrapped: "{year} Wrapped", wrapped_sub: "Spitifyの一年を振り返ろう。", wrapped_cta: "スタート!", wrapped_for_you: "あなたへ", jam_join: "参加", jam_create: "作成", jam_paste: "貼り付け", jam_share: "共有", jam_copy: "コピー", volume_mixer: "ミキサー", reset: "リセット", score: "楽譜", measures: "拍子", tap_tempo: "TAP TEMPO", start_metro: "開始", stop_metro: "停止" },
  ko: { chip_all: "전체", chip_music: "음악", chip_podcasts: "팟캐스트", chip_friends: "친구", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "톱 곡 {year}", wrapped_in_music: "{year} 음악", wrapped_your_wrapped: "{year} Wrapped", wrapped_sub: "Spitify의 한 해를 다시 만나보세요.", wrapped_cta: "시작!", wrapped_for_you: "추천", jam_join: "참여", jam_create: "만들기", jam_paste: "붙여넣기", jam_share: "공유", jam_copy: "복사", volume_mixer: "믹서", reset: "초기화", score: "악보", measures: "박자", tap_tempo: "TAP TEMPO", start_metro: "시작", stop_metro: "중지" },
  vi: { chip_all: "Tất cả", chip_music: "Âm nhạc", chip_podcasts: "Podcast", chip_friends: "Bạn bè", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "Top bài hát {year}", wrapped_in_music: "{year} Âm nhạc", wrapped_your_wrapped: "{year} Wrapped", wrapped_sub: "Nhìn lại năm của bạn trên Spitify.", wrapped_cta: "Bắt đầu!", wrapped_for_you: "Cho bạn", jam_join: "Tham gia", jam_create: "Tạo phòng", jam_paste: "Dán", jam_share: "Chia sẻ", jam_copy: "Sao chép", volume_mixer: "Bộ trộn", reset: "Đặt lại", score: "Bản nhạc", measures: "Nhịp", tap_tempo: "TAP TEMPO", start_metro: "BẮT ĐẦU", stop_metro: "DỪNG" },
  zh: { chip_all: "全部", chip_music: "音乐", chip_podcasts: "播客", chip_friends: "好友", chip_wrapped: "Wrapped", wrapped_party: "Wrapped Party", wrapped_top_songs: "热门歌曲 {year}", wrapped_in_music: "{year} 音乐", wrapped_your_wrapped: "{year} Wrapped", wrapped_sub: "回顾你在 Spitify 的一年。", wrapped_cta: "出发!", wrapped_for_you: "为你推荐", jam_join: "加入", jam_create: "创建房间", jam_paste: "粘贴", jam_share: "分享链接", jam_copy: "复制链接", volume_mixer: "音量混音", reset: "重置", score: "乐谱", measures: "拍号", tap_tempo: "TAP TEMPO", start_metro: "开始", stop_metro: "停止" },
};

export function detectLocale(): DesktopLocale {
  const raw = (typeof navigator !== "undefined" ? navigator.language : "it").slice(0, 2).toLowerCase();
  if (raw in DICT) return raw as DesktopLocale;
  return "en";
}

export function t(key: string, params?: Record<string, string | number>, locale: DesktopLocale = detectLocale()): string {
  let str = DICT[locale]?.[key] ?? DICT.en[key] ?? key;
  if (params) {
    for (const [k, v] of Object.entries(params)) {
      str = str.replace(`{${k}}`, String(v));
    }
  }
  return str;
}
