all: compile-client

compile-client: ../Shared/Shared/Arguments/*.java ../Shared/Shared/*.java Client/*.java
	javac -d ../Compiled ../Shared/Shared/Arguments/*.java ../Shared/Shared/*.java Client/*.java

clean:
	rm -rf ../Compiled/*

# clean:
# 	rm -f Client/*.class
# 	rm -f ../Shared/Shared/*.class ../Shared/Shared/Arguments/*.class
