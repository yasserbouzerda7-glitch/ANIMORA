-- ANIMORA PostgreSQL Schema & Row-Level Security (RLS) for Supabase
-- Run or migrate this script in your Supabase SQL Editor when enabling cloud sync via SUPABASE_URL & SUPABASE_ANON_KEY.
-- Google OAuth must be enabled under Authentication -> Providers -> Google in Supabase.

create extension if not exists "pgcrypto";

-- 1. PROFILES
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  google_id text unique,
  username text not null unique,
  email text not null,
  avatar_url text,
  bio text default '',
  role text not null default 'USER' check (role in ('USER', 'ADMIN')),
  preferred_language text not null default 'ar' check (preferred_language in ('ar', 'en', 'fr')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.profiles add column if not exists google_id text;
alter table public.profiles add column if not exists account_status text not null default 'ACTIVE';

-- 2. ANIME CATALOG CACHE
create table if not exists public.anime (
  id bigint primary key,
  mal_id bigint,
  title_romaji text not null,
  title_english text,
  title_native text,
  cover_image_url text,
  banner_image_url text,
  synopsis text default '',
  format text default 'TV',
  genres text[] default '{}',
  season text,
  season_year int,
  episodes_count int,
  status text default 'FINISHED',
  average_score int default 0,
  popularity int default 0,
  studio text,
  is_featured boolean not null default false,
  trailer_url text,
  trailer_site text,
  trailer_thumbnail_url text,
  last_synced_at timestamptz,
  updated_at timestamptz not null default now()
);

alter table public.anime add column if not exists trailer_url text;
alter table public.anime add column if not exists trailer_site text;
alter table public.anime add column if not exists trailer_thumbnail_url text;
alter table public.anime add column if not exists last_synced_at timestamptz;

-- 3. ANIME SEASONS & RELATIONS
create table if not exists public.anime_seasons (
  id uuid primary key default gen_random_uuid(),
  anime_id bigint not null references public.anime(id) on delete cascade,
  related_anime_id bigint not null,
  relation_type text not null default 'SEQUEL',
  season_label text not null,
  sort_order int not null default 1,
  release_year int
);

-- 3B. MANAGED ANIME SEASONS (Standalone Season Entity)
create table if not exists public.managed_seasons (
  id text primary key,
  anime_id bigint not null references public.anime(id) on delete cascade,
  season_number int not null check (season_number >= 1),
  title text not null,
  synopsis text default '',
  release_year int,
  episode_count_hint int,
  cover_image_url text,
  status text not null default 'FINISHED',
  updated_at timestamptz not null default now(),
  unique (anime_id, season_number)
);

-- 4. EPISODES
create table if not exists public.episodes (
  id text primary key,
  anime_id bigint not null references public.anime(id) on delete cascade,
  season_number int not null default 1,
  episode_number int not null,
  title text,
  thumbnail_url text,
  duration_seconds int default 1440,
  air_date text,
  synopsis text,
  intro_start_ms bigint default 0,
  intro_end_ms bigint default 0,
  outro_start_ms bigint default 0,
  outro_end_ms bigint default 0,
  unique (anime_id, season_number, episode_number)
);

alter table public.episodes add column if not exists intro_start_ms bigint default 0;
alter table public.episodes add column if not exists intro_end_ms bigint default 0;
alter table public.episodes add column if not exists outro_start_ms bigint default 0;
alter table public.episodes add column if not exists outro_end_ms bigint default 0;

-- 5. VIDEO SOURCES (Streaming Source Manager & Modular Provider Health)
create table if not exists public.video_sources (
  id uuid primary key default gen_random_uuid(),
  anime_id bigint not null references public.anime(id) on delete cascade,
  season_number int not null default 1,
  episode_number int not null,
  source_name text not null,
  source_type text not null check (source_type in ('DIRECT_MP4', 'HLS_M3U8', 'OFFICIAL_EMBED')),
  url text not null,
  language text not null default 'JA',
  subtitle_language text not null default 'AR',
  quality text not null default '1080p',
  status text not null default 'ACTIVE' check (status in ('ACTIVE', 'AVAILABLE', 'BROKEN', 'TEMPORARILY_UNAVAILABLE', 'DISABLED', 'EXPIRED', 'REQUIRES_REVIEW')),
  provider_id text not null default 'supabase',
  rights_status text not null default 'AUTHORIZED',
  last_verified_at timestamptz,
  last_error text,
  expires_at timestamptz,
  intro_start_ms bigint default 0,
  intro_end_ms bigint default 0,
  outro_start_ms bigint default 0,
  outro_end_ms bigint default 0,
  is_primary boolean not null default false,
  priority_order int not null default 0,
  added_by uuid references public.profiles(id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.video_sources add column if not exists provider_id text not null default 'supabase';
alter table public.video_sources add column if not exists rights_status text not null default 'AUTHORIZED';
alter table public.video_sources add column if not exists last_verified_at timestamptz;
alter table public.video_sources add column if not exists last_error text;
alter table public.video_sources add column if not exists expires_at timestamptz;
alter table public.video_sources add column if not exists intro_start_ms bigint default 0;
alter table public.video_sources add column if not exists intro_end_ms bigint default 0;
alter table public.video_sources add column if not exists outro_start_ms bigint default 0;
alter table public.video_sources add column if not exists outro_end_ms bigint default 0;

-- 6. WATCH HISTORY
create table if not exists public.watch_history (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  anime_id bigint not null references public.anime(id) on delete cascade,
  season_number int not null default 1,
  episode_number int not null,
  watched_at timestamptz not null default now(),
  unique (user_id, anime_id, season_number, episode_number)
);

-- 7. WATCH PROGRESS
create table if not exists public.watch_progress (
  id text primary key,
  user_id uuid not null references public.profiles(id) on delete cascade,
  anime_id bigint not null references public.anime(id) on delete cascade,
  season_number int not null default 1,
  episode_number int not null,
  position_ms bigint not null default 0,
  duration_ms bigint not null default 0,
  completed boolean not null default false,
  updated_at timestamptz not null default now(),
  unique (user_id, anime_id, season_number, episode_number)
);

-- 8. FAVORITES
create table if not exists public.favorites (
  user_id uuid not null references public.profiles(id) on delete cascade,
  anime_id bigint not null references public.anime(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, anime_id)
);

-- 9. WATCHLIST
create table if not exists public.watchlist (
  user_id uuid not null references public.profiles(id) on delete cascade,
  anime_id bigint not null references public.anime(id) on delete cascade,
  status text not null check (status in ('PLAN_TO_WATCH', 'WATCHING', 'COMPLETED', 'ON_HOLD', 'DROPPED')),
  updated_at timestamptz not null default now(),
  primary key (user_id, anime_id)
);

-- 10. RATINGS
create table if not exists public.ratings (
  user_id uuid not null references public.profiles(id) on delete cascade,
  anime_id bigint not null references public.anime(id) on delete cascade,
  score int not null check (score between 1 and 10),
  updated_at timestamptz not null default now(),
  primary key (user_id, anime_id)
);

-- 11. COMMENTS & REPLIES
create table if not exists public.comments (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  anime_id bigint not null references public.anime(id) on delete cascade,
  episode_number int,
  parent_comment_id uuid references public.comments(id) on delete cascade,
  content text not null,
  is_spoiler boolean not null default false,
  likes_count int not null default 0,
  created_at timestamptz not null default now()
);

alter table public.comments add column if not exists parent_comment_id uuid references public.comments(id) on delete cascade;

-- 12. REPORTS
create table if not exists public.reports (
  id uuid primary key default gen_random_uuid(),
  comment_id uuid not null references public.comments(id) on delete cascade,
  reporter_id uuid not null references public.profiles(id) on delete cascade,
  reason text not null,
  status text not null default 'OPEN' check (status in ('OPEN', 'RESOLVED', 'DISMISSED')),
  created_at timestamptz not null default now()
);

-- 13. APP SETTINGS
create table if not exists public.app_settings (
  key text primary key,
  value text not null,
  updated_at timestamptz not null default now()
);

-- 14. USER SETTINGS
create table if not exists public.user_settings (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  theme_mode text not null default 'OBSIDIAN_VIOLET',
  preferred_subtitle_lang text not null default 'AR',
  auto_play_next boolean not null default true,
  data_saver boolean not null default false,
  notifications_enabled boolean not null default true,
  public_profile_enabled boolean not null default true,
  updated_at timestamptz not null default now()
);

-- 15. NOTIFICATIONS
create table if not exists public.notifications (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  title text not null,
  body text not null,
  anime_id bigint references public.anime(id) on delete set null,
  notification_type text not null default 'SYSTEM',
  artwork_url text,
  is_read boolean not null default false,
  created_at timestamptz not null default now()
);

-- 16. FOLLOWED ANIME & AIRING REMINDERS
create table if not exists public.followed_anime (
  user_id uuid not null references public.profiles(id) on delete cascade,
  anime_id bigint not null references public.anime(id) on delete cascade,
  reminder_enabled boolean not null default true,
  next_airing_at timestamptz,
  created_at timestamptz not null default now(),
  primary key (user_id, anime_id)
);

-- 17. SYNC & ADMIN AUDIT LOGS
create table if not exists public.sync_logs (
  id uuid primary key default gen_random_uuid(),
  sync_type text not null,
  status text not null,
  items_synced int not null default 0,
  message text default '',
  created_at timestamptz not null default now()
);

create table if not exists public.audit_logs (
  id uuid primary key default gen_random_uuid(),
  admin_user_id uuid not null references public.profiles(id) on delete cascade,
  admin_username text not null,
  action text not null,
  target_type text not null,
  target_id text not null,
  details text default '',
  created_at timestamptz not null default now()
);

-- HELPER: SERVER-SIDE ADMIN CHECK (NEVER TRUST CLIENT CLAIMS)
create or replace function public.is_admin()
returns boolean language sql stable security definer as $$
  select exists (
    select 1 from public.profiles
    where id = auth.uid() and role = 'ADMIN' and account_status = 'ACTIVE'
  );
$$;

-- ENABLE RLS ON ALL TABLES
alter table public.profiles enable row level security;
alter table public.anime enable row level security;
alter table public.anime_seasons enable row level security;
alter table public.managed_seasons enable row level security;
alter table public.episodes enable row level security;
alter table public.video_sources enable row level security;
alter table public.watch_history enable row level security;
alter table public.watch_progress enable row level security;
alter table public.favorites enable row level security;
alter table public.watchlist enable row level security;
alter table public.ratings enable row level security;
alter table public.comments enable row level security;
alter table public.reports enable row level security;
alter table public.app_settings enable row level security;
alter table public.user_settings enable row level security;
alter table public.notifications enable row level security;
alter table public.followed_anime enable row level security;
alter table public.sync_logs enable row level security;
alter table public.audit_logs enable row level security;

-- RLS POLICIES (IDEMPOTENT DROP/CREATE FOR MIGRATIONS)
drop policy if exists "Public profiles readable" on public.profiles;
drop policy if exists "Users insert own profile as USER" on public.profiles;
drop policy if exists "Users update own profile without role change" on public.profiles;
drop policy if exists "Admins manage profiles" on public.profiles;
create policy "Public profiles readable" on public.profiles for select using (true);
create policy "Users insert own profile as USER" on public.profiles for insert with check (auth.uid() = id and role = 'USER' and account_status = 'ACTIVE');
create policy "Users update own profile without role change" on public.profiles for update using (auth.uid() = id) with check (auth.uid() = id and role = (select role from public.profiles where id = auth.uid()) and account_status = (select account_status from public.profiles where id = auth.uid()));
create policy "Admins manage profiles" on public.profiles for all using (public.is_admin());

drop policy if exists "Catalog readable by all" on public.anime;
drop policy if exists "Admins manage anime" on public.anime;
create policy "Catalog readable by all" on public.anime for select using (true);
create policy "Admins manage anime" on public.anime for all using (public.is_admin());

drop policy if exists "Seasons readable by all" on public.anime_seasons;
drop policy if exists "Admins manage seasons" on public.anime_seasons;
create policy "Seasons readable by all" on public.anime_seasons for select using (true);
create policy "Admins manage seasons" on public.anime_seasons for all using (public.is_admin());

drop policy if exists "Managed seasons readable by all" on public.managed_seasons;
drop policy if exists "Admins manage managed seasons" on public.managed_seasons;
create policy "Managed seasons readable by all" on public.managed_seasons for select using (true);
create policy "Admins manage managed seasons" on public.managed_seasons for all using (public.is_admin());

drop policy if exists "Episodes readable by all" on public.episodes;
drop policy if exists "Admins manage episodes" on public.episodes;
create policy "Episodes readable by all" on public.episodes for select using (true);
create policy "Admins manage episodes" on public.episodes for all using (public.is_admin());

drop policy if exists "Active sources readable" on public.video_sources;
drop policy if exists "Admins manage video sources" on public.video_sources;
create policy "Active sources readable" on public.video_sources for select using (status in ('ACTIVE', 'AVAILABLE') or public.is_admin());
create policy "Admins manage video sources" on public.video_sources for all using (public.is_admin());

drop policy if exists "Users manage own watch history" on public.watch_history;
create policy "Users manage own watch history" on public.watch_history for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "Users manage own watch progress" on public.watch_progress;
create policy "Users manage own watch progress" on public.watch_progress for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "Users manage own favorites" on public.favorites;
create policy "Users manage own favorites" on public.favorites for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "Users manage own watchlist" on public.watchlist;
create policy "Users manage own watchlist" on public.watchlist for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "Users manage own ratings" on public.ratings;
create policy "Users manage own ratings" on public.ratings for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "Comments readable by all" on public.comments;
drop policy if exists "Authenticated users create comments" on public.comments;
drop policy if exists "Authors or admins delete comments" on public.comments;
create policy "Comments readable by all" on public.comments for select using (true);
create policy "Authenticated users create comments" on public.comments for insert with check (auth.uid() = user_id);
create policy "Authors or admins delete comments" on public.comments for delete using (auth.uid() = user_id or public.is_admin());

drop policy if exists "Authenticated users submit reports" on public.reports;
drop policy if exists "Admins manage reports" on public.reports;
create policy "Authenticated users submit reports" on public.reports for insert with check (auth.uid() = reporter_id);
create policy "Admins manage reports" on public.reports for all using (public.is_admin());

drop policy if exists "App settings readable by all" on public.app_settings;
drop policy if exists "Admins manage app settings" on public.app_settings;
create policy "App settings readable by all" on public.app_settings for select using (true);
create policy "Admins manage app settings" on public.app_settings for all using (public.is_admin());

drop policy if exists "Users manage own settings" on public.user_settings;
create policy "Users manage own settings" on public.user_settings for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "Users read own notifications" on public.notifications;
drop policy if exists "Users update own notifications" on public.notifications;
drop policy if exists "Admins insert notifications" on public.notifications;
create policy "Users read own notifications" on public.notifications for select using (auth.uid() = user_id);
create policy "Users update own notifications" on public.notifications for update using (auth.uid() = user_id) with check (auth.uid() = user_id);
create policy "Admins insert notifications" on public.notifications for insert with check (public.is_admin());

drop policy if exists "Users manage own followed anime" on public.followed_anime;
create policy "Users manage own followed anime" on public.followed_anime for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "Admins manage sync logs" on public.sync_logs;
create policy "Admins manage sync logs" on public.sync_logs for all using (public.is_admin());

drop policy if exists "Admins manage audit logs" on public.audit_logs;
create policy "Admins manage audit logs" on public.audit_logs for all using (public.is_admin());
