all: compile-server-tcp

compile-server-tcp: ../Shared/Shared/Arguments/*.java ../Shared/Shared/*.java Server/TCP/*.java Server/Common/*.java Server/LockManager/*.java
	javac -d ../Compiled -Xlint:unchecked ../Shared/Shared/Arguments/*.java ../Shared/Shared/*.java Server/TCP/*.java Server/Common/*.java Server/LockManager/*.java

clean:
	rm -rf ../Compiled/*

# clean:
# 	rm -f Server/Common/*.class Server/RMI/*.class 
# 	rm -f ../Shared/Shared/Arguments/*.class ../Shared/Shared/*.class
