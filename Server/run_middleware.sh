# Usage: ./middleware.sh middleware_port flight_name flight_port car_name car_port room_name room_port

java -cp '../Compiled' Server.TCP.Middleware $1 $2 $3 $4 $5 $6 $7
