# comp512-project
See the Server and Client folder README files for script usage details.

## Demo
Start the ResourceManagers:

```
cd Server/
./run_server.sh Flights 4028 # Run from lab2-21
./run_server.sh Cars 4029 # Run from lab2-25
./run_server.sh Rooms 4030 # Run from lab2-23
```

Start the Middleware:
```
# Run from lab2-19
cd Server/
./run_middleware.sh 4031 lab2-21 4028 lab2-25 4029 lab2-23 4030
```

Start the client(s) using the middleware hostname/port:
```
cd Client/
./run_client.sh lab2-19 4031
```
