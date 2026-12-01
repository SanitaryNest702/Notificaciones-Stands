> Ejecutar `Main.java` para ver las listas.

Se utilizaron métodos que ya estaban en el proyecto.
### Tarea 1:
* Para la primera actividad se utilizó `listarEditorialesSaldadas()` las agrupa con `getEditorial()` y con el método `estadoPagaCompleta()` para las saldadas. Si la editorial tiene una saldada esta entra en la lista mostrando cuál se saldó

### Tarea 2:
* Con el metdodo `listarSaldosPendientes()` toma las reservaciones activas que no están saldadas, trabaja en conjuntocon los métodos `getCostoAplicable`, `getMontoPagado` y `getSaldoPendiente`. la fecha limite se saca con el método `getFechaVigencia` si el stand está reservado pero si está ocupado se utiliza `getFechaMaximaPago`

Estos en el main se apartan y pagan con `reservar()` y `registrarPago()`, avanzo el reloj y se llama a los 2 métodos