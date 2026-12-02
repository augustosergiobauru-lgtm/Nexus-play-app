create table if not exists public.nexus_resume_positions (
  user_id uuid not null references auth.users(id) on delete cascade,
  channel_id uuid not null references public.channels(id) on delete cascade,
  position_ms bigint not null check (position_ms >= 0),
  updated_at timestamptz not null,
  primary key (user_id, channel_id)
);

alter table public.nexus_resume_positions enable row level security;
create index if not exists nexus_resume_channel_idx on public.nexus_resume_positions(channel_id);

create policy nexus_resume_read on public.nexus_resume_positions
  for select to authenticated using (user_id = (select auth.uid()));
create policy nexus_resume_insert on public.nexus_resume_positions
  for insert to authenticated with check (user_id = (select auth.uid()));
create policy nexus_resume_update on public.nexus_resume_positions
  for update to authenticated using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

grant select, insert, update on public.nexus_resume_positions to authenticated;
revoke all on public.nexus_resume_positions from public, anon;

create function public.save_nexus_resume(p_channel_id uuid, p_position_ms bigint, p_updated_at timestamptz)
returns void language plpgsql security invoker set search_path = '' as $$
begin
  if (select auth.uid()) is null or p_position_ms < 0 or p_updated_at is null then
    raise exception 'INVALID_RESUME_POSITION' using errcode = '22023';
  end if;
  insert into public.nexus_resume_positions (user_id, channel_id, position_ms, updated_at)
  values ((select auth.uid()), p_channel_id, p_position_ms, p_updated_at)
  on conflict (user_id, channel_id) do update set
    position_ms = excluded.position_ms,
    updated_at = excluded.updated_at
  where nexus_resume_positions.updated_at < excluded.updated_at;
end $$;

revoke all on function public.save_nexus_resume(uuid,bigint,timestamptz) from public, anon;
grant execute on function public.save_nexus_resume(uuid,bigint,timestamptz) to authenticated;
