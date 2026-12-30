create table if not exists public.rate_limits (
  id text primary key,
  hits int not null,
  reset_at timestamptz not null
);

alter table public.rate_limits enable row level security;
revoke all on public.rate_limits from anon, authenticated;
grant select, insert, update, delete on public.rate_limits to service_role;

create or replace function public.hit_rate_limit(p_id text, p_max int, p_window_ms int)
returns int
language plpgsql
set search_path = ''
as $$
declare
  v_hits int;
  v_reset timestamptz;
begin
  insert into public.rate_limits as t (id, hits, reset_at)
  values (p_id, 1, now() + make_interval(secs => p_window_ms / 1000.0))
  on conflict (id) do update set
    hits = case when t.reset_at < now() then 1 else least(t.hits + 1, p_max + 1) end,
    reset_at = case when t.reset_at < now() then excluded.reset_at else t.reset_at end
  returning t.hits, t.reset_at into v_hits, v_reset;

  if random() < 0.01 then
    delete from public.rate_limits where reset_at < now() - interval '1 day';
  end if;

  if v_hits > p_max then
    return greatest(1, ceil(extract(epoch from (v_reset - now())))::int);
  end if;
  return 0;
end;
$$;

revoke execute on function public.hit_rate_limit(text, int, int) from public, anon, authenticated;
grant execute on function public.hit_rate_limit(text, int, int) to service_role;