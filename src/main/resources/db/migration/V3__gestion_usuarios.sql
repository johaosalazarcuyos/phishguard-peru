-- HU-18: gestión de usuarios del panel desde el propio panel.
-- Un usuario creado (o restablecido) por un administrador entra con una contraseña temporal que debe cambiar.
alter table administrador add column debe_cambiar_password boolean not null default false;
-- Las sesiones iniciadas antes de este momento se cierran (desactivación, cambio de rol o de contraseña).
alter table administrador add column sesiones_validas_desde timestamp(6) with time zone;
