-- Stop if a patient could not become a user account.
do $$
begin
    if exists (select 1 from patients
               where email is null or trim(email) = '' or password is null) then
        raise exception 'patients without email or password exist: fix or remove them before migrating';
    end if;
end $$;

-- Earlier migrations inserted ids by hand, so the id counters lag behind the data.
select setval(pg_get_serial_sequence('users', 'id'), greatest((select max(id) from users), 1));
select setval(pg_get_serial_sequence('roles', 'id'), greatest((select max(id) from roles), 1));
select setval(pg_get_serial_sequence('resources', 'id'), greatest((select max(id) from resources), 1));

alter table users
    add column phone_number text,
    add column insurance boolean not null default false,
    -- The clinic a CLINIC_STAFF account works for.
    add column clinic_id bigint references resources(id);

-- Sign-in uses the lowercase email. This fails if two users differ only by letter case.
update users set email = lower(trim(email));

insert into roles(name) values ('PATIENT');
update roles set name = 'CLINIC_STAFF' where name = 'ASSISTANT';

-- Two patients with the same email become one account; the newest wins.
-- If the email already belongs to a user, that user keeps their own password.
insert into users(username, first_name, last_name, email, password, phone_number, insurance)
select distinct on (lower(trim(email)))
       lower(trim(email)), coalesce(first_name, ''), coalesce(last_name, ''),
       lower(trim(email)), password, phone_number, coalesce(insurance, false)
from patients
order by lower(trim(email)), id desc
on conflict (email) do update
    set phone_number = excluded.phone_number,
        insurance = excluded.insurance;

insert into user_role(user_id, role_id)
select distinct u.id, r.id
from patients p
join users u on u.email = lower(trim(p.email))
cross join roles r
where r.name = 'PATIENT'
on conflict do nothing;

-- Point appointments at users. The patients table stays as a fallback for now.
alter table appointments drop constraint appointments_patient_id_fkey;

update appointments a
set patient_id = u.id
from patients p
join users u on u.email = lower(trim(p.email))
where a.patient_id = p.id;

alter table appointments
    add constraint appointments_patient_id_fkey foreign key (patient_id) references users(id);
